package com.example.SIGR.services;

import com.example.SIGR.config.MinistereInterceptor;
import com.example.SIGR.dto.request.PartageEvaluationRequest;
import com.example.SIGR.dto.request.ReponsePartageRequest;
import com.example.SIGR.dto.response.PartageEvaluationResponse;
import com.example.SIGR.dto.response.PiecePartageResponse;
import com.example.SIGR.dto.response.PratiqueTransferableResponse;
import com.example.SIGR.dto.response.StructurePartageResponse;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.EvaluationRepository;
import com.example.SIGR.repository.PartageEvaluationRepository;
import com.example.SIGR.repository.PiecePartageEvaluationRepository;
import com.example.SIGR.repository.UniteAdministrativeRepository;
import com.example.SIGR.security.SecurityUtils;
import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Partage d'une évaluation de risque avec une autre structure, qui prend en
 * charge une partie du risque (stratégie « Transférer (ou partager) »).
 *
 * - Partager : profils qui gèrent les évaluations (Manager Risque,
 *   Correspondant Risque, Responsable Risque, super admin).
 * - Répondre (accepter / refuser) : Manager Risque et Responsable Risque du
 *   ministère destinataire, ou Correspondant Risque de la structure destinataire.
 * - Consulter : les agents des ministères d'origine et de destination.
 *
 * La structure destinataire peut relever d'un autre ministère : les lectures
 * se font hors filtre ministère, les droits étant vérifiés ici. Elle peut
 * aussi être hors du système (assureur, prestataire…) : le transfert est
 * alors enregistré au statut « Transmis », sans réponse attendue.
 *
 * Transfert global : tout le risque est confié, aucun autre transfert actif
 * ne peut coexister. Transfert partiel : une partie des bonnes pratiques
 * inexistantes de l'évaluation est confiée ; une même pratique ne peut être
 * confiée qu'à un seul destinataire à la fois.
 */
@Service
public class PartageEvaluationService {

    public static final List<String> PROFILS_PARTAGE =
            List.of("SUPER_ADMIN", "MANAGER_RISQUE", "CORRESPONDANT_RISQUE", "RESPONSABLE_RISQUES");
    private static final List<String> PROFILS_REPONSE_MINISTERE = List.of("MANAGER_RISQUE", "RESPONSABLE_RISQUES");
    private static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Transferts qui engagent encore le destinataire */
    private static final List<StatutPartage> ACTIFS =
            List.of(StatutPartage.EN_ATTENTE, StatutPartage.ACCEPTE, StatutPartage.TRANSMIS);

    private static final int PIECES_MAX = 5;
    private static final long TAILLE_MAX = 5L * 1024 * 1024;
    private static final Map<String, String> TYPES_AUTORISES = Map.of(
            "pdf", "application/pdf",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "doc", "application/msword",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xls", "application/vnd.ms-excel",
            "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final PartageEvaluationRepository repository;
    private final PiecePartageEvaluationRepository pieceRepository;
    private final EvaluationRepository evaluationRepository;
    private final UniteAdministrativeRepository uniteRepository;
    private final AgentRepository agentRepository;
    private final NotificationService notificationService;
    private final EntityManager entityManager;

    public PartageEvaluationService(PartageEvaluationRepository repository,
                                    PiecePartageEvaluationRepository pieceRepository,
                                    EvaluationRepository evaluationRepository,
                                    UniteAdministrativeRepository uniteRepository,
                                    AgentRepository agentRepository,
                                    NotificationService notificationService,
                                    EntityManager entityManager) {
        this.repository = repository;
        this.pieceRepository = pieceRepository;
        this.evaluationRepository = evaluationRepository;
        this.uniteRepository = uniteRepository;
        this.agentRepository = agentRepository;
        this.notificationService = notificationService;
        this.entityManager = entityManager;
    }

    // ================= LECTURE =================

    /** Structures pouvant recevoir le partage : toutes, sauf celle du risque */
    @Transactional(readOnly = true)
    public List<StructurePartageResponse> structures(String codeEvaluation) {
        String origine = uniteOrigine(trouverEvaluationAccessible(codeEvaluation)).getCode();
        return sansFiltre(() -> uniteRepository.findAll().stream()
                .filter(u -> !u.getCode().equals(origine))
                .map(u -> new StructurePartageResponse(u.getCode(), u.getLibelle(),
                        u.getMinistere() != null ? u.getMinistere().getCode() : null,
                        u.getMinistere() != null ? u.getMinistere().getSigle() : null))
                .sorted(Comparator.comparing((StructurePartageResponse s) -> Objects.toString(s.sigleMinistere(), ""))
                        .thenComparing(StructurePartageResponse::libelle, String.CASE_INSENSITIVE_ORDER))
                .toList());
    }

    /** Partages d'une évaluation (fiche de l'évaluation) */
    @Transactional(readOnly = true)
    public List<PartageEvaluationResponse> pourEvaluation(String codeEvaluation) {
        trouverEvaluationAccessible(codeEvaluation);
        return sansFiltre(() -> toResponses(repository.findByEvaluation_CodeOrderByDatePartageDesc(codeEvaluation)));
    }

    /**
     * Bonnes pratiques inexistantes de l'évaluation, candidates au transfert
     * partiel, avec celles déjà confiées à un destinataire.
     */
    @Transactional(readOnly = true)
    public List<PratiqueTransferableResponse> pratiques(String codeEvaluation) {
        Evaluation evaluation = trouverEvaluationAccessible(codeEvaluation);
        return sansFiltre(() -> {
            Map<String, String> confiees = pratiquesConfiees(codeEvaluation);
            return pratiquesInexistantes(evaluation).stream()
                    .map(pr -> new PratiqueTransferableResponse(pr, confiees.containsKey(cle(pr)), confiees.get(cle(pr))))
                    .toList();
        });
    }

    /** Partages reçus par la structure (ou le ministère) de l'utilisateur */
    @Transactional(readOnly = true)
    public List<PartageEvaluationResponse> recus() {
        String ministere = SecurityUtils.getCurrentMinistereCode();
        String unite = SecurityUtils.getCurrentCodeUnite();
        return sansFiltre(() -> {
            List<PartageEvaluation> liste;
            if (SecurityUtils.isSuperAdmin()) liste = repository.findAllByOrderByDatePartageDesc();
            else if (SecurityUtils.hasAuthority("CORRESPONDANT_RISQUE")) liste = unite == null ? List.of() : repository.findByUniteDestinataire_CodeOrderByDatePartageDesc(unite);
            else liste = ministere == null ? List.of() : repository.findByUniteDestinataire_Ministere_CodeOrderByDatePartageDesc(ministere);
            return toResponses(liste);
        });
    }

    /** Partages envoyés par la structure (ou le ministère) de l'utilisateur */
    @Transactional(readOnly = true)
    public List<PartageEvaluationResponse> envoyes() {
        String ministere = SecurityUtils.getCurrentMinistereCode();
        String unite = SecurityUtils.getCurrentCodeUnite();
        return sansFiltre(() -> {
            List<PartageEvaluation> liste;
            if (SecurityUtils.isSuperAdmin()) liste = repository.findAllByOrderByDatePartageDesc();
            else if (SecurityUtils.hasAuthority("CORRESPONDANT_RISQUE")) liste = unite == null ? List.of() : repository.findByUniteOrigine_CodeOrderByDatePartageDesc(unite);
            else liste = ministere == null ? List.of() : repository.findByUniteOrigine_Ministere_CodeOrderByDatePartageDesc(ministere);
            return toResponses(liste);
        });
    }

    // ================= ÉCRITURE =================

    @Transactional
    public PartageEvaluationResponse partager(String codeEvaluation, PartageEvaluationRequest q, List<MultipartFile> fichiers) {
        if (PROFILS_PARTAGE.stream().noneMatch(SecurityUtils::hasAuthority)) {
            throw new AccessDeniedException("Votre profil ne permet pas de partager une évaluation.");
        }
        Evaluation evaluation = trouverEvaluationAccessible(codeEvaluation);
        UniteAdministrative origine = uniteOrigine(evaluation);
        List<MultipartFile> pieces = fichiers == null ? List.of()
                : fichiers.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (pieces.size() > PIECES_MAX) {
            throw new RuntimeException("Joignez au plus " + PIECES_MAX + " pièces justificatives.");
        }
        pieces.forEach(this::verifierFichier);

        return sansFiltre(() -> {
            // ----- Destinataire : structure du système ou structure extérieure
            String codeUnite = vide(q.codeUniteDestinataire());
            String externe = vide(q.structureExterne());
            if ((codeUnite == null) == (externe == null)) {
                throw new RuntimeException("Choisissez une structure de la liste ou saisissez le nom d'une autre structure.");
            }
            UniteAdministrative destinataire = null;
            if (codeUnite != null) {
                destinataire = uniteRepository.findByCode(codeUnite)
                        .orElseThrow(() -> new RuntimeException("Structure introuvable : " + codeUnite));
                if (destinataire.getCode().equals(origine.getCode())) {
                    throw new RuntimeException("Choisissez une autre structure que celle qui porte le risque.");
                }
            } else {
                String nom = externe;
                destinataire = uniteRepository.findAll().stream()
                        .filter(u -> nom.equalsIgnoreCase(Objects.toString(u.getCode(), "").trim())
                                || nom.equalsIgnoreCase(Objects.toString(u.getLibelle(), "").trim()))
                        .findFirst().orElse(null);
                if (destinataire != null) {
                    throw new RuntimeException("« " + nom + " » existe déjà dans le système (" + destinataire.getLibelle().trim()
                            + ") : choisissez-la dans la liste.");
                }
            }
            if (q.echeance() != null && q.echeance().isBefore(LocalDate.now())) {
                throw new RuntimeException("L'échéance ne peut pas être dans le passé.");
            }

            // ----- Étendue du transfert
            List<PartageEvaluation> actifs = repository.findByEvaluation_CodeOrderByDatePartageDesc(codeEvaluation)
                    .stream().filter(p -> ACTIFS.contains(p.getStatut())).toList();
            actifs.stream().filter(p -> p.getTypeTransfert() == TypeTransfert.GLOBAL).findFirst().ifPresent(p -> {
                throw new RuntimeException("Ce risque est déjà transféré globalement à " + p.getLibelleDestinataire()
                        + " (" + p.getStatut().getLibelle().toLowerCase(Locale.ROOT) + ").");
            });
            String pratiquesTexte = null;
            if (q.typeTransfert() == TypeTransfert.GLOBAL) {
                if (!actifs.isEmpty()) {
                    throw new RuntimeException("Des transferts partiels de ce risque sont en cours ("
                            + actifs.stream().map(PartageEvaluation::getLibelleDestinataire).distinct().collect(Collectors.joining(", "))
                            + ") : annulez-les avant un transfert global.");
                }
            } else {
                List<String> inexistantes = pratiquesInexistantes(evaluation);
                if (inexistantes.isEmpty()) {
                    throw new RuntimeException("Cette évaluation n'a aucune bonne pratique inexistante à transférer.");
                }
                Map<String, String> parCle = new LinkedHashMap<>();
                inexistantes.forEach(pr -> parCle.putIfAbsent(cle(pr), pr));
                Map<String, String> confiees = pratiquesConfiees(codeEvaluation);
                LinkedHashSet<String> choisies = new LinkedHashSet<>();
                for (String pr : q.pratiques() == null ? List.<String>of() : q.pratiques()) {
                    if (pr == null || pr.isBlank()) continue;
                    String connue = parCle.get(cle(pr));
                    if (connue == null) {
                        throw new RuntimeException("« " + pr.trim() + " » n'est pas une bonne pratique inexistante de cette évaluation.");
                    }
                    if (confiees.containsKey(cle(pr))) {
                        throw new RuntimeException("« " + connue + " » est déjà confiée à " + confiees.get(cle(pr)) + ".");
                    }
                    choisies.add(connue);
                }
                if (choisies.isEmpty()) {
                    throw new RuntimeException("Choisissez au moins une bonne pratique à transférer.");
                }
                pratiquesTexte = String.join("\n", choisies);
            }

            boolean versExterne = destinataire == null;
            PartageEvaluation p = new PartageEvaluation()
                    .setCode(genererCode())
                    .setEvaluation(evaluation)
                    .setUniteOrigine(origine)
                    .setUniteDestinataire(destinataire)
                    .setStructureExterne(versExterne ? externe : null)
                    .setTypeTransfert(q.typeTransfert())
                    .setPratiquesTransferees(pratiquesTexte)
                    .setEcheance(q.echeance())
                    .setMessage(vide(q.message()))
                    .setStatut(versExterne ? StatutPartage.TRANSMIS : StatutPartage.EN_ATTENTE)
                    .setPartagePar(SecurityUtils.getCurrentUser())
                    .setDatePartage(LocalDateTime.now());
            p = repository.save(p);
            enregistrerPieces(p, pieces);

            if (!versExterne) {
                String libelleRisque = libelleRisque(p);
                String etendue = p.getTypeTransfert() == TypeTransfert.GLOBAL
                        ? "la totalité du risque « " + libelleRisque + " »"
                        : "une partie du risque « " + libelleRisque + " », soit les bonnes pratiques suivantes :\n- "
                          + String.join("\n- ", p.getPratiquesTransfereesList());
                String description = origine.getLibelle() + " transfère à votre structure (" + destinataire.getLibelle()
                        + ") " + etendue
                        + (p.getEcheance() != null ? "\n\nÉchéance : " + FR.format(p.getEcheance()) : "")
                        + (p.getMessage() != null ? "\n\nMessage : " + p.getMessage() : "")
                        + (pieces.isEmpty() ? "" : "\n\nPièces justificatives jointes : " + pieces.size())
                        + "\n\nAcceptez ou refusez ce transfert depuis « Évaluations partagées ».";
                notificationService.notifierAgents(TypeNotification.PARTAGE_EVALUATION_RECU,
                        p.getTypeTransfert().getLibelle() + " d'un risque : " + libelleRisque, description,
                        p.getCode(), libelleRisque, SeveriteAlerte.MOYENNE, destinatairesReponse(destinataire), false);
            }
            return toResponses(List.of(p)).get(0);
        });
    }

    /** Pièce justificative, pour les agents concernés par le partage */
    @Transactional(readOnly = true)
    public PiecePartageEvaluation piece(String codePartage, String idPiece) {
        return sansFiltre(() -> {
            PartageEvaluation p = trouver(codePartage);
            if (!peutConsulter(p)) {
                throw new AccessDeniedException("Vous n'avez pas accès à ce partage.");
            }
            return pieceRepository.findByIdAndPartage_Code(idPiece, codePartage)
                    .orElseThrow(() -> new RuntimeException("Pièce introuvable."));
        });
    }

    @Transactional
    public PartageEvaluationResponse repondre(String code, ReponsePartageRequest q) {
        return sansFiltre(() -> {
            PartageEvaluation p = trouver(code);
            if (!peutRepondre(p)) {
                throw new AccessDeniedException("Seule la structure destinataire peut répondre à ce partage.");
            }
            if (p.getStatut() != StatutPartage.EN_ATTENTE) {
                throw new RuntimeException("Ce partage a déjà reçu une réponse (" + p.getStatut().getLibelle() + ").");
            }
            boolean accepte = Boolean.TRUE.equals(q.accepte());
            if (!accepte && vide(q.commentaire()) == null) {
                throw new RuntimeException("Indiquez le motif du refus.");
            }
            p.setStatut(accepte ? StatutPartage.ACCEPTE : StatutPartage.REFUSE)
                    .setReponduPar(SecurityUtils.getCurrentUser())
                    .setDateReponse(LocalDateTime.now())
                    .setCommentaireReponse(vide(q.commentaire()));
            repository.save(p);

            String libelleRisque = libelleRisque(p);
            String description = p.getUniteDestinataire().getLibelle() + (accepte ? " a accepté" : " a refusé")
                    + (p.getTypeTransfert() == TypeTransfert.GLOBAL ? " le risque « " : " la partie du risque « ")
                    + libelleRisque + " » que vous lui avez transféré" + (p.getTypeTransfert() == TypeTransfert.GLOBAL ? "." : "e.")
                    + (p.getCommentaireReponse() != null ? "\n\nCommentaire : " + p.getCommentaireReponse() : "");
            Set<Agent> destinataires = new LinkedHashSet<>();
            agentRepository.findByMatricule(p.getPartagePar()).filter(a -> Boolean.TRUE.equals(a.getEnabled())).ifPresent(destinataires::add);
            notificationService.notifierAgents(TypeNotification.PARTAGE_EVALUATION_REPONSE,
                    "Partage " + (accepte ? "accepté" : "refusé") + " : " + libelleRisque, description,
                    p.getCode(), libelleRisque, accepte ? SeveriteAlerte.FAIBLE : SeveriteAlerte.MOYENNE, destinataires, false);
            return toResponses(List.of(p)).get(0);
        });
    }

    /**
     * Annulation par la structure d'origine : tant que le destinataire n'a
     * pas répondu, ou à tout moment pour une structure hors du système.
     */
    @Transactional
    public PartageEvaluationResponse annuler(String code) {
        return sansFiltre(() -> {
            PartageEvaluation p = trouver(code);
            if (!peutAnnuler(p)) {
                throw new AccessDeniedException("Seule la structure qui a partagé l'évaluation peut annuler ce partage, tant qu'il est en attente.");
            }
            p.setStatut(StatutPartage.ANNULE)
                    .setReponduPar(SecurityUtils.getCurrentUser())
                    .setDateReponse(LocalDateTime.now());
            return toResponses(List.of(repository.save(p))).get(0);
        });
    }

    // ================= DROITS =================

    private boolean peutRepondre(PartageEvaluation p) {
        if (p.getStatut() != StatutPartage.EN_ATTENTE || p.isExterne()) return false;
        if (SecurityUtils.isSuperAdmin()) return true;
        UniteAdministrative dest = p.getUniteDestinataire();
        if (SecurityUtils.hasAuthority("CORRESPONDANT_RISQUE")) {
            return dest.getCode().equals(SecurityUtils.getCurrentCodeUnite());
        }
        return PROFILS_REPONSE_MINISTERE.stream().anyMatch(SecurityUtils::hasAuthority)
                && dest.getMinistere() != null
                && dest.getMinistere().getCode().equals(SecurityUtils.getCurrentMinistereCode());
    }

    private boolean peutAnnuler(PartageEvaluation p) {
        if (p.getStatut() != StatutPartage.EN_ATTENTE && p.getStatut() != StatutPartage.TRANSMIS) return false;
        if (SecurityUtils.isSuperAdmin()) return true;
        if (PROFILS_PARTAGE.stream().noneMatch(SecurityUtils::hasAuthority)) return false;
        return concerne(p.getUniteOrigine());
    }

    /** Agents des ministères (ou, pour un correspondant, des structures) d'origine et de destination */
    private boolean peutConsulter(PartageEvaluation p) {
        if (SecurityUtils.isSuperAdmin()) return true;
        return concerne(p.getUniteOrigine()) || (p.getUniteDestinataire() != null && concerne(p.getUniteDestinataire()));
    }

    private static boolean concerne(UniteAdministrative u) {
        if (SecurityUtils.hasAuthority("CORRESPONDANT_RISQUE")) {
            return u.getCode().equals(SecurityUtils.getCurrentCodeUnite());
        }
        return u.getMinistere() != null && u.getMinistere().getCode().equals(SecurityUtils.getCurrentMinistereCode());
    }

    /** Agents de la structure destinataire, plus Manager et Responsable Risque de son ministère */
    private Set<Agent> destinatairesReponse(UniteAdministrative dest) {
        Set<Agent> agents = new LinkedHashSet<>(agentRepository.findByUnite_CodeAndEnabledTrue(dest.getCode()));
        if (dest.getMinistere() != null) {
            for (String profil : PROFILS_REPONSE_MINISTERE) {
                agents.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(dest.getMinistere().getCode(), profil));
            }
        }
        return agents;
    }

    // ================= OUTILS =================

    /** Évaluation lue AVEC le filtre ministère / UA : garantit que l'utilisateur y a accès */
    private Evaluation trouverEvaluationAccessible(String code) {
        return evaluationRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Évaluation introuvable : " + code));
    }

    private static UniteAdministrative uniteOrigine(Evaluation e) {
        Risque r = e.getRisque();
        if (r == null || r.getProcessus() == null || r.getProcessus().getUnite() == null) {
            throw new RuntimeException("La structure qui porte ce risque est inconnue : partage impossible.");
        }
        return r.getProcessus().getUnite();
    }

    /** Bonnes pratiques inexistantes de l'évaluation, une par ligne du champ */
    private static List<String> pratiquesInexistantes(Evaluation e) {
        String texte = e.getControleInexistants();
        if (texte == null || texte.isBlank()) return List.of();
        LinkedHashMap<String, String> uniques = new LinkedHashMap<>();
        Arrays.stream(texte.split("\\r?\\n")).map(String::trim).filter(v -> !v.isEmpty())
                .forEach(v -> uniques.putIfAbsent(cle(v), v));
        return new ArrayList<>(uniques.values());
    }

    /** Pratiques déjà confiées par un transfert actif → nom du destinataire */
    private Map<String, String> pratiquesConfiees(String codeEvaluation) {
        Map<String, String> confiees = new HashMap<>();
        for (PartageEvaluation p : repository.findByEvaluation_CodeOrderByDatePartageDesc(codeEvaluation)) {
            if (!ACTIFS.contains(p.getStatut())) continue;
            p.getPratiquesTransfereesList().forEach(pr -> confiees.putIfAbsent(cle(pr), p.getLibelleDestinataire()));
        }
        return confiees;
    }

    private static String cle(String pratique) {
        return pratique.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private void verifierFichier(MultipartFile f) {
        if (f.getSize() > TAILLE_MAX) {
            throw new RuntimeException("« " + f.getOriginalFilename() + " » dépasse la taille maximale de 5 Mo.");
        }
        if (!TYPES_AUTORISES.containsKey(extension(nettoyerNomFichier(f.getOriginalFilename())))) {
            throw new RuntimeException("« " + f.getOriginalFilename()
                    + " » : type de fichier non autorisé. Formats acceptés : PDF, PNG, JPG, Word, Excel.");
        }
    }

    private void enregistrerPieces(PartageEvaluation p, List<MultipartFile> fichiers) {
        for (MultipartFile f : fichiers) {
            String nom = nettoyerNomFichier(f.getOriginalFilename());
            byte[] contenu;
            try {
                contenu = f.getBytes();
            } catch (IOException e) {
                throw new RuntimeException("Lecture du fichier « " + nom + " » impossible.");
            }
            pieceRepository.save(new PiecePartageEvaluation()
                    .setPartage(p)
                    .setNomFichier(nom)
                    .setTypeMime(TYPES_AUTORISES.get(extension(nom)))
                    .setTaille((long) contenu.length)
                    .setContenu(contenu)
                    .setDateDepot(LocalDateTime.now())
                    .setDeposePar(SecurityUtils.getCurrentUser()));
        }
    }

    private static String nettoyerNomFichier(String original) {
        String nom = original == null ? "" : original;
        nom = nom.substring(Math.max(nom.lastIndexOf('/'), nom.lastIndexOf('\\')) + 1);
        nom = nom.replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (nom.isEmpty()) {
            throw new RuntimeException("Nom de fichier invalide.");
        }
        return nom.length() > 255 ? nom.substring(nom.length() - 255) : nom;
    }

    private static String extension(String nomFichier) {
        int point = nomFichier.lastIndexOf('.');
        return point < 0 ? "" : nomFichier.substring(point + 1).toLowerCase(Locale.ROOT);
    }

    private PartageEvaluation trouver(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Partage introuvable : " + code));
    }

    private String genererCode() {
        long n = repository.count() + 1;
        String code;
        do {
            code = "PART_" + String.format("%04d", n++);
        } while (repository.existsByCode(code));
        return code;
    }

    private static String libelleRisque(PartageEvaluation p) {
        Risque r = p.getEvaluation().getRisque();
        return r != null ? r.getLibelle() : p.getEvaluation().getCode();
    }

    private String nom(String matricule) {
        if (matricule == null) return null;
        return agentRepository.findByMatricule(matricule)
                .map(a -> a.getPrenoms() + " " + a.getNom())
                .orElse(matricule);
    }

    private static String vide(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    /**
     * Exécute une lecture hors filtres ministère / UA (structure destinataire
     * d'un autre ministère), puis rétablit les filtres comme
     * MinistereInterceptor les avait posés.
     */
    private <T> T sansFiltre(Supplier<T> action) {
        Session session = entityManager.unwrap(Session.class);
        boolean ministere = session.getEnabledFilter("ministereFilter") != null;
        boolean ua = session.getEnabledFilter("uaFilter") != null;
        session.disableFilter("ministereFilter");
        session.disableFilter("uaFilter");
        try {
            return action.get();
        } finally {
            if (ministere) {
                String code = SecurityUtils.getCurrentMinistereCode();
                session.enableFilter("ministereFilter")
                        .setParameter("codeMinistere", code != null ? code : MinistereInterceptor.AUCUN_MINISTERE);
            }
            if (ua) {
                String code = SecurityUtils.getCurrentCodeUnite();
                session.enableFilter("uaFilter")
                        .setParameter("codeUnite", code != null ? code : MinistereInterceptor.AUCUNE_UNITE);
            }
        }
    }

    private List<PartageEvaluationResponse> toResponses(List<PartageEvaluation> partages) {
        if (partages.isEmpty()) return List.of();
        Map<String, List<PiecePartageResponse>> pieces = pieceRepository
                .listerMetadonnees(partages.stream().map(PartageEvaluation::getCode).toList())
                .stream().collect(Collectors.groupingBy(PiecePartageResponse::codePartage));
        return partages.stream().map(p -> toResponse(p, pieces.getOrDefault(p.getCode(), List.of()))).toList();
    }

    private PartageEvaluationResponse toResponse(PartageEvaluation p, List<PiecePartageResponse> pieces) {
        Evaluation e = p.getEvaluation();
        Risque r = e.getRisque();
        StrategieRisque s = e.getStrategieRisqueCalculee();
        UniteAdministrative o = p.getUniteOrigine();
        UniteAdministrative d = p.getUniteDestinataire();
        return new PartageEvaluationResponse(
                p.getCode(),
                p.getStatut(),
                p.getStatut().getLibelle(),
                e.getCode(),
                r != null ? r.getCode() : null,
                r != null ? r.getLibelle() : null,
                r != null && r.getProcessus() != null ? r.getProcessus().getLibelle() : null,
                e.getScoreInherent(),
                e.getScoreResiduel(),
                s != null ? s.getLabel() : null,
                o.getCode(), o.getLibelle(), o.getMinistere() != null ? o.getMinistere().getSigle() : null,
                d != null ? d.getCode() : null,
                p.getLibelleDestinataire(),
                d != null && d.getMinistere() != null ? d.getMinistere().getSigle() : null,
                p.isExterne(),
                p.getTypeTransfert(),
                p.getTypeTransfert().getLibelle(),
                p.getPratiquesTransfereesList(),
                pieces,
                p.getEcheance(),
                p.getMessage(),
                p.getPartagePar(),
                nom(p.getPartagePar()),
                p.getDatePartage(),
                p.getReponduPar(),
                nom(p.getReponduPar()),
                p.getDateReponse(),
                p.getCommentaireReponse(),
                peutRepondre(p),
                peutAnnuler(p)
        );
    }
}
