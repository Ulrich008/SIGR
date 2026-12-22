package com.example.SIGR.services;

import com.example.SIGR.dto.request.AvisRisqueRequest;
import com.example.SIGR.dto.request.RisqueRequest;
import com.example.SIGR.dto.request.SuiviRecommandationRequest;
import com.example.SIGR.dto.response.AvisHistoriqueResponse;
import com.example.SIGR.dto.response.RisqueResponse;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.*;
import com.example.SIGR.security.SecurityUtils;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.DefaultRevisionEntity;
import org.hibernate.envers.query.AuditEntity;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class RisqueServiceImpl implements RisqueService {

    private final RisqueRepository risqueRepository;
    private final ProcessusRepository processusRepository;
    private final CartographieRisquesRepository cartographieRepository;
    private final AgentRepository agentRepository;
    private final EvaluationRepository evaluationRepository;
    private final NotificationService notificationService;
    private final CategorieRisqueService categorieRisqueService;

    @PersistenceContext
    private EntityManager entityManager;

    public RisqueServiceImpl(
            RisqueRepository risqueRepository,
            ProcessusRepository processusRepository,
            CartographieRisquesRepository cartographieRepository,
            AgentRepository agentRepository,
            EvaluationRepository evaluationRepository,
            NotificationService notificationService,
            CategorieRisqueService categorieRisqueService
    ) {
        this.notificationService = notificationService;
        this.categorieRisqueService = categorieRisqueService;
        this.risqueRepository = risqueRepository;
        this.processusRepository = processusRepository;
        this.cartographieRepository = cartographieRepository;
        this.agentRepository = agentRepository;
        this.evaluationRepository = evaluationRepository;
    }

    /**
     * ================= CREATION =================
     */
    @Override
    public RisqueResponse create(
            RisqueRequest request
    ) {

        // ================= LIBELLE =================

        if (risqueRepository.existsByLibelleIgnoreCase(
                request.getLibelle()
        )) {

            throw new RuntimeException(
                    "Libellé déjà utilisé : "
                            + request.getLibelle()
            );
        }

        // ================= PROCESSUS =================

        Processus processus =
                processusRepository
                        .findByCode(request.getCodeProcessus())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Processus introuvable : "
                                                + request.getCodeProcessus()
                                )
                        );

        // ================= FINALITE =================

        verifierFinalitesAppartiennentAuProcessus(processus, request.getFinalitesEffectives());

        // ================= CARTOGRAPHIE =================

        CartographieRisques cartographie =
                getCartographie(
                        request.getCodeCartographie()
                );

        // ================= GENERATION CODE =================
        // Format : R_<sigleUA><séquence sur 3 chiffres>, séquence propre à l'UA

        String sigleUnite = processus.getUnite().getCode();

        long total =
                risqueRepository.countByProcessus_Unite_Code(sigleUnite) + 1;

        String code =
                "R_" + sigleUnite + String.format("%03d", total);

        while (risqueRepository.existsByCode(code)) {

            total++;

            code = "R_" + sigleUnite + String.format("%03d", total);
        }

        // ================= CREATION =================

        Risque risque = new Risque();

        risque.setCode(code);

        risque.setLibelle(request.getLibelle());
        risque.setFinalitesList(request.getFinalitesEffectives());
        risque.setDescription(request.getDescription() == null || request.getDescription().isBlank() ? null : request.getDescription().trim());
        risque.setFacteursDeclencheursList(request.getFacteursDeclencheurs());
        risque.setCauseProbableList(request.getCauseProbable());
        risque.setConsequenceProbableList(
                request.getConsequenceProbable()
        );
        risque.setBonnesPratiquesList(request.getBonnesPratiques());
        appliquerModeCalculMaitrise(risque, request);
        // Le statut est désormais entièrement piloté par le système : ACTIF
        // à la création, puis EN_COURS/MAITRISE selon les évaluations
        // (voir EvaluationServiceImpl), et CLOTURE via l'action dédiée du
        // CCI (voir cloturer() ci-dessous) — jamais saisi manuellement.
        risque.setStatut(StatutRisque.ACTIF);
        risque.setStrategieRisque(request.getStrategieRisque());
        risque.setDateIdentification(
                request.getDateIdentification()
        );
        appliquerCategorie(risque, request);

        risque.setProcessus(processus);
        risque.setCartographie(cartographie);
        risque.setAvis(request.getAvis());
        risque.setMotif(request.getMotif());
        risque.setTransmis(request.getTransmis() != null ? request.getTransmis() : false);

        Risque saved =
                risqueRepository.save(risque);

        return toResponse(saved);
    }

    /**
     * ================= GET BY CODE =================
     */
    @Override
    public RisqueResponse getByCode(
            String code
    ) {

        Risque risque =
                risqueRepository.findByCode(code)
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Risque introuvable : "
                                                + code
                                )
                        );

        return toResponse(risque);
    }

    /**
     * ================= GET ALL =================
     */
    @Override
    public List<RisqueResponse> getAll() {

        return risqueRepository.findAll()
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * ================= RISQUES D'UN BLOC DE VALIDATION GLOBALE =================
     */
    @Override
    public List<RisqueResponse> getParBlocValidation(String codeBloc, String codeMinistere, boolean blocValide) {
        List<Risque> risques = blocValide
                ? risqueRepository.findByCodeValidationGlobale(codeBloc)
                : risqueRepository.findByProcessus_Unite_Ministere_Code(codeMinistere);
        return risques.stream()
                .map(this::toResponse)
                .sorted(java.util.Comparator
                        .comparing(RisqueResponse::getScoreResiduel,
                                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))
                        .thenComparing(RisqueResponse::getCode,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    /**
     * ================= UPDATE =================
     */
    @Override
    public RisqueResponse updateByCode(
            String code,
            RisqueRequest request
    ) {

        Risque risque =
                risqueRepository.findByCode(code)
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Risque introuvable : "
                                                + code
                                )
                        );

        verifierRisqueModifiable(risque);

        // IGF 2.3 : un risque validé qui est modifié doit être revalidé
        if (risque.getEtapeValidation() == EtapeValidation.VALIDEE) {
            risque.setEtapeValidation(EtapeValidation.FORMALISATION);
            risque.setAvis(null);
            risque.setMotif(null);
            risque.setTransmis(false);
        }

        return updateEntity(
                risque,
                request
        );
    }

    /**
     * Un risque transmis (etapeValidation != FORMALISATION) est verrouillé
     * pour le Responsable des risques : il ne redevient modifiable qu'une
     * fois revenu à Formalisation (différé jusqu'au bout par le Pilote).
     * Le SUPER_ADMIN n'est pas soumis à ce verrou (accès total).
     */
    private void verifierRisqueModifiable(Risque risque) {
        if (SecurityUtils.hasAuthority("SUPER_ADMIN")) {
            return;
        }

        boolean enCoursDeValidation = Boolean.TRUE.equals(risque.getTransmis())
                && risque.getEtapeValidation() != EtapeValidation.FORMALISATION;

        if (enCoursDeValidation) {
            throw new RuntimeException(
                    "Ce risque est en cours de validation (transmis) et ne peut plus être modifié."
            );
        }
    }

    /**
     * ================= TRANSMETTRE =================
     *
     * Le Manager Risque transmet au CCI, pour pré-validation, un risque
     * qu'il a formulé (ou corrigé après un différé / rejet). Seule
     * transmission du circuit : ensuite, CCI et Responsable Risque (DG)
     * font avancer ou revenir le dossier par leur avis (validerAvis).
     */
    @Override
    public RisqueResponse transmettre(String code) {

        Risque risque =
                risqueRepository.findByCode(code)
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Risque introuvable : " + code
                                )
                        );

        if (!SecurityUtils.hasAuthority("SUPER_ADMIN")
                && !SecurityUtils.hasAuthority("MANAGER_RISQUE")) {
            throw new AccessDeniedException(
                    "Seul le Manager Risque peut transmettre un risque au CCI"
            );
        }

        if (risque.getEtapeValidation() != EtapeValidation.FORMALISATION) {
            throw new RuntimeException(
                    "Ce risque n'est pas en formulation : il est déjà dans le circuit de validation."
            );
        }

        // IGF 2.3 — validations successives : le processus doit être validé
        // avant ses risques ; les risques identifiés sont validés avant leur
        // évaluation (qui suit ensuite son propre circuit).
        Processus processus = risque.getProcessus();
        if (processus == null || !processus.getValidation().estValide()) {
            throw new RuntimeException(
                    "Le processus de ce risque doit d'abord être validé (CCI puis DG) avant de transmettre le risque."
            );
        }

        risque.setEtapeValidation(EtapeValidation.CCI);
        risque.setAvis(AvisRisque.EN_ATTENTE);
        risque.setTransmis(true);
        // Le motif d'un éventuel différé / rejet précédent est volontairement
        // conservé : il reste consultable tant qu'un nouvel avis ne l'a pas
        // remplacé (et l'historique Envers en garde trace).

        Risque sauvegarde = risqueRepository.save(risque);
        notifierSansBloquer(sauvegarde, EtapeValidation.FORMALISATION, null);
        return toResponse(sauvegarde);
    }

    /**
     * ================= VALIDER / DIFFÉRER / REJETER =================
     *
     * Avis du CCI (pré-validation, étape CCI) ou du Responsable Risque / DG
     * (validation, étape RESPONSABLE). Ne modifie que l'avis, le motif et
     * l'étape — jamais le contenu du risque.
     *
     * - Valider  : CCI -> RESPONSABLE ; RESPONSABLE -> VALIDEE.
     * - Différer / Rejeter (motif obligatoire) : retour à FORMALISATION
     *   chez le Manager Risque, qui corrige puis retransmet.
     *
     * Chaque avis est notifié aux acteurs concernés (voir
     * NotificationService.notifierCircuitRisque).
     */
    @Override
    public RisqueResponse validerAvis(
            String code,
            AvisRisqueRequest request
    ) {

        Risque risque =
                risqueRepository.findByCode(code)
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Risque introuvable : "
                                                + code
                                )
                        );

        EtapeValidation etapeActuelle = risque.getEtapeValidation();

        verifierEtapeCorrespondAuProfil(etapeActuelle);

        if (request.getAvis() == null || request.getAvis() == AvisRisque.EN_ATTENTE) {
            throw new RuntimeException(
                    "Avis invalide : choisissez Valider, Différer ou Rejeter"
            );
        }

        boolean motifRequis =
                request.getAvis() == AvisRisque.DIFFERE
                        || request.getAvis() == AvisRisque.REJETE;

        if (motifRequis
                && (request.getMotif() == null || request.getMotif().isBlank())) {

            throw new RuntimeException(
                    "Le motif est obligatoire en cas de différé ou de rejet"
            );
        }

        risque.setAvis(request.getAvis());
        risque.setMotif(request.getMotif());

        String matriculeEmetteur = SecurityUtils.getCurrentUser();
        if (matriculeEmetteur != null) {
            agentRepository.findByMatricule(matriculeEmetteur)
                    .ifPresent(risque::setEmetteurAvis);
        }

        if (request.getAvis() == AvisRisque.VALIDE) {
            risque.setEtapeValidation(
                    etapeActuelle == EtapeValidation.CCI
                            ? EtapeValidation.RESPONSABLE
                            : EtapeValidation.VALIDEE
            );
        } else {
            // Différé ou rejeté, par le CCI comme par le DG : le risque
            // revient en formulation chez le Manager Risque.
            risque.setEtapeValidation(EtapeValidation.FORMALISATION);
            risque.setTransmis(false);
        }

        Risque sauvegarde = risqueRepository.save(risque);
        notifierSansBloquer(sauvegarde, etapeActuelle, request.getAvis());
        return toResponse(sauvegarde);
    }

    /**
     * Un dossier ne peut recevoir un avis que du profil correspondant à
     * son étape actuelle (SUPER_ADMIN contourne cette règle) :
     * CCI à l'étape CCI, Responsable Risque (DG) à l'étape RESPONSABLE.
     */
    private void verifierEtapeCorrespondAuProfil(EtapeValidation etapeActuelle) {

        boolean etapeAvecAvis = etapeActuelle == EtapeValidation.CCI
                || etapeActuelle == EtapeValidation.RESPONSABLE;

        if (!etapeAvecAvis) {
            throw new RuntimeException(
                    "Ce risque n'attend aucun avis (il est en formulation ou déjà validé)."
            );
        }

        if (SecurityUtils.hasAuthority("SUPER_ADMIN")) {
            return;
        }

        boolean autorise = etapeActuelle == EtapeValidation.CCI
                ? SecurityUtils.hasAuthority("CCI")
                : SecurityUtils.hasAuthority("RESPONSABLE_RISQUES");

        if (!autorise) {
            throw new AccessDeniedException(
                    "Ce dossier n'est pas à votre étape de validation"
            );
        }
    }

    /**
     * La décision est déjà enregistrée : un échec d'envoi de notification
     * (SMTP indisponible, etc.) ne doit pas la faire échouer.
     */
    private void notifierSansBloquer(Risque risque, EtapeValidation etapeDeDepart, AvisRisque avis) {
        try {
            notificationService.notifierCircuitRisque(risque, etapeDeDepart, avis);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(RisqueServiceImpl.class)
                    .warn("Notification du circuit de validation impossible pour {}", risque.getCode(), e);
        }
    }

    /**
     * ================= DELETE =================
     */
    @Override
    public void deleteByCode(
            String code
    ) {

        Risque risque =
                risqueRepository.findByCode(code)
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Risque introuvable : "
                                                + code
                                )
                        );

        risqueRepository.delete(risque);
    }

    /**
     * ================= CLÔTURE =================
     *
     * Action manuelle réservée au CCI (indépendante du circuit de
     * validation de la cartographie) : confirme que le risque est
     * effectivement résolu, à n'importe quelle étape.
     */
    @Override
    public RisqueResponse cloturer(String code) {

        Risque risque = risqueRepository.findByCode(code)
                .orElseThrow(() ->
                        new RuntimeException("Risque introuvable : " + code)
                );

        if (risque.getStatut() == StatutRisque.CLOTURE) {
            throw new RuntimeException("Ce risque est déjà clôturé.");
        }

        risque.setStatut(StatutRisque.CLOTURE);

        return toResponse(risqueRepository.save(risque));
    }

    /**
     * ================= HISTORIQUE DES AVIS DE VALIDATION =================
     *
     * avis/motif/etapeValidation sont de simples colonnes sur Risque,
     * écrasées à chaque nouvelle décision (voir validerAvis/transmettre) :
     * seul le dernier avis est donc visible via RisqueResponse. Ici, on
     * reconstitue l'historique complet en relisant les révisions Envers de
     * l'entité (déjà activées via @Audited sur Risque, jusque-là jamais
     * exploitées), en ne gardant que les révisions où avis, motif ou
     * étape ont réellement changé — les autres sauvegardes de Risque
     * (déclenchées par exemple par la création d'une évaluation) sont
     * ainsi filtrées.
     */
    @Override
    public List<AvisHistoriqueResponse> getHistoriqueAvis(String code) {

        Risque risque = risqueRepository.findByCode(code)
                .orElseThrow(() ->
                        new RuntimeException("Risque introuvable : " + code)
                );

        AuditReader auditReader = AuditReaderFactory.get(entityManager);

        @SuppressWarnings("unchecked")
        List<Object[]> revisions = auditReader.createQuery()
                .forRevisionsOfEntity(Risque.class, false, true)
                .add(AuditEntity.id().eq(risque.getId()))
                .addOrder(AuditEntity.revisionNumber().asc())
                .getResultList();

        List<AvisHistoriqueResponse> historique = new ArrayList<>();

        // État "avant création" : permet à la boucle de détecter tout
        // changement dès la première transmission, sans faire apparaître
        // la révision de création elle-même (avis encore null à ce stade).
        AvisRisque dernierAvis = null;
        EtapeValidation derniereEtape = EtapeValidation.FORMALISATION;
        String dernierMotif = null;

        for (Object[] tuple : revisions) {

            Risque snapshot = (Risque) tuple[0];
            DefaultRevisionEntity revisionInfo = (DefaultRevisionEntity) tuple[1];

            AvisRisque avisSnapshot = snapshot.getAvis();
            EtapeValidation etapeSnapshot = snapshot.getEtapeValidation();
            String motifSnapshot = snapshot.getMotif();

            boolean change =
                    !Objects.equals(avisSnapshot, dernierAvis)
                            || !Objects.equals(etapeSnapshot, derniereEtape)
                            || !Objects.equals(motifSnapshot, dernierMotif);

            if (change) {

                String matriculeAuteur = snapshot.getUpdatedBy();

                String nomAuteur = matriculeAuteur != null
                        ? agentRepository.findByMatricule(matriculeAuteur)
                                .map(a -> a.getNom() + " " + a.getPrenoms())
                                .orElse(matriculeAuteur)
                        : null;

                historique.add(new AvisHistoriqueResponse(
                        LocalDateTime.ofInstant(
                                Instant.ofEpochMilli(revisionInfo.getTimestamp()),
                                ZoneId.systemDefault()
                        ),
                        avisSnapshot,
                        motifSnapshot,
                        etapeSnapshot,
                        matriculeAuteur,
                        nomAuteur
                ));
            }

            dernierAvis = avisSnapshot;
            derniereEtape = etapeSnapshot;
            dernierMotif = motifSnapshot;
        }

        return historique;
    }

    /**
     * ================= UPDATE ENTITY =================
     */
    private RisqueResponse updateEntity(
            Risque risque,
            RisqueRequest request
    ) {

        // ================= LIBELLE =================

        if (risqueRepository.existsByLibelleIgnoreCaseAndCodeNot(
                request.getLibelle(), risque.getCode()
        )) {

            throw new RuntimeException(
                    "Libellé déjà utilisé : " + request.getLibelle()
            );
        }

        // ================= PROCESSUS =================

        Processus processus =
                processusRepository
                        .findByCode(request.getCodeProcessus())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Processus introuvable : "
                                                + request.getCodeProcessus()
                                )
                        );

        // ================= FINALITE =================

        verifierFinalitesAppartiennentAuProcessus(processus, request.getFinalitesEffectives());

        // ================= CARTOGRAPHIE =================

        CartographieRisques cartographie =
                getCartographie(
                        request.getCodeCartographie()
                );

        // ================= UPDATE =================

        risque.setLibelle(request.getLibelle());
        risque.setFinalitesList(request.getFinalitesEffectives());
        risque.setDescription(request.getDescription() == null || request.getDescription().isBlank() ? null : request.getDescription().trim());
        risque.setFacteursDeclencheursList(request.getFacteursDeclencheurs());
        risque.setCauseProbableList(
                request.getCauseProbable()
        );
        risque.setConsequenceProbableList(
                request.getConsequenceProbable()
        );
        risque.setBonnesPratiquesList(request.getBonnesPratiques());
        appliquerModeCalculMaitrise(risque, request);
        risque.setStrategieRisque(request.getStrategieRisque());
        risque.setDateIdentification(
                request.getDateIdentification()
        );
        appliquerCategorie(risque, request);

        risque.setProcessus(processus);
        risque.setCartographie(cartographie);
        // avis / motif / transmis / etapeValidation ne sont volontairement PAS
        // repris depuis la requête ici : ce sont les seules données du circuit
        // de validation, et cette mise à jour générique du contenu du risque
        // (accessible à MANAGER_RISQUE/SUPER_ADMIN) ne doit pas pouvoir
        // les contourner. Seuls transmettre() et validerAvis() — avec leurs
        // vérifications d'étape et de motif obligatoire — sont autorisés à
        // les modifier.
        // statut n'est pas non plus repris : il est désormais piloté par le
        // système (ACTIF à la création, EN_COURS/MAITRISE selon les
        // évaluations, CLOTURE via cloturer() réservé au CCI).

        Risque updated =
                risqueRepository.save(risque);

        return toResponse(updated);
    }

    /**
     * ================= RESPONSE =================
     */
    private RisqueResponse toResponse(
            Risque risque
    ) {

        RisqueResponse response = new RisqueResponse(
                risque.getId(),
                risque.getCode(),
                risque.getLibelle(),
                risque.getFinalite(),
                risque.getCauseProbableList(),
                risque.getConsequenceProbableList(),
                risque.getBonnesPratiquesList(),
                risque.getStatut(),
                risque.getStrategieRisque(),
                risque.getDateIdentification(),

                risque.getProcessus() != null
                        ? risque.getProcessus().getCode()
                        : null,

                risque.getProcessus() != null
                        ? risque.getProcessus().getLibelle()
                        : null,

                risque.getCartographie() != null
                        ? risque.getCartographie().getCode()
                        : null,

                risque.getTypeRisque(),

                risque.getAvis(),
                risque.getMotif(),
                risque.getTransmis() != null ? risque.getTransmis() : false,
                risque.getEtapeValidation(),

                risque.getEmetteurAvis() != null
                        ? risque.getEmetteurAvis().getMatricule()
                        : null,

                risque.getEmetteurAvis() != null
                        ? risque.getEmetteurAvis().getNom() + " " + risque.getEmetteurAvis().getPrenoms()
                        : null,

                risque.getEmetteurAvis() != null && risque.getEmetteurAvis().getProfil() != null
                        ? risque.getEmetteurAvis().getProfil().getCode()
                        : null,

                risque.getEmetteurAvis() != null && risque.getEmetteurAvis().getProfil() != null
                        ? risque.getEmetteurAvis().getProfil().getLibelle()
                        : null,

                evaluationRepository.existsByRisque_Code(risque.getCode()),

                risque.getStatutSuivi(),
                risque.getDecisionSuivi(),
                risque.getDateDecisionSuivi()
        );

        response.withDefinition(risque);
        response.setModeCalculMaitrise(risque.getModeCalculMaitrise());
        response.setPoidsBonnesPratiques(risque.getPoidsBonnesPratiquesMap());
        response.withCriticite(
                evaluationRepository.findFirstByRisqueOrderByCreatedAtDesc(risque).orElse(null)
        );
        return response;
    }

    /**
     * ================= MODE DE CALCUL DE LA MAÎTRISE (IGF 1.2) =================
     * En mode PONDERE, chaque bonne pratique doit porter un poids entre 1 et
     * 100, et la somme des poids de chaque catégorie (prévention, protection)
     * contenant au moins une pratique doit valoir exactement 100. Les poids
     * de pratiques retirées du risque sont ignorés.
     */
    private void appliquerModeCalculMaitrise(Risque risque, RisqueRequest request) {

        com.example.SIGR.entity.ModeCalculMaitrise mode = request.getModeCalculMaitrise() != null
                ? request.getModeCalculMaitrise()
                : com.example.SIGR.entity.ModeCalculMaitrise.LINEAIRE;

        risque.setModeCalculMaitrise(mode);

        if (mode == com.example.SIGR.entity.ModeCalculMaitrise.LINEAIRE) {
            risque.setPoidsBonnesPratiquesMap(null);
            return;
        }

        java.util.Map<String, Integer> poidsRecus = request.getPoidsBonnesPratiques() != null
                ? request.getPoidsBonnesPratiques()
                : java.util.Map.of();
        java.util.Map<String, Integer> poids = new java.util.LinkedHashMap<>();

        for (String prefixe : List.of("[Prévention]", "[Protection]")) {

            List<String> pratiques = risque.getBonnesPratiquesList().stream()
                    .filter(p -> p.startsWith(prefixe))
                    .toList();

            if (pratiques.isEmpty()) {
                continue;
            }

            int somme = 0;
            for (String pratique : pratiques) {
                Integer valeur = poidsRecus.get(pratique);
                if (valeur == null || valeur < 1 || valeur > 100) {
                    throw new IllegalArgumentException(
                            "Mode pondéré : un poids entre 1 et 100 est requis pour « "
                                    + pratique + " »"
                    );
                }
                poids.put(pratique, valeur);
                somme += valeur;
            }

            if (somme != 100) {
                throw new IllegalArgumentException(
                        "Mode pondéré : la somme des poids des bonnes pratiques de "
                                + (prefixe.equals("[Prévention]") ? "prévention" : "protection")
                                + " doit être égale à 100 (actuellement " + somme + ")"
                );
            }
        }

        risque.setPoidsBonnesPratiquesMap(poids);
    }

    /**
     * ================= SUIVI DES ACTIONS DE MITIGATION =================
     */
    @Override
    public RisqueResponse enregistrerSuivi(String code, SuiviRecommandationRequest request) {
        Risque risque = risqueRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Risque introuvable : " + code));

        risque.setStatutSuivi(request.getStatutSuivi());
        risque.setDecisionSuivi(request.getDecision());
        risque.setDateDecisionSuivi(LocalDateTime.now());

        return toResponse(risqueRepository.save(risque));
    }

    /**
     * La finalité renseignée doit être l'une de celles réellement formalisées
     * sur le processus sélectionné (Processus.finalite, texte séparé par des
     * points-virgules) : évite qu'un risque se retrouve rattaché à une
     * finalité arbitraire, y compris en cas d'appel API direct contournant
     * le sélecteur du formulaire.
     */
    /** DGI : au moins une finalité, chacune formalisée sur le processus */
    private void verifierFinalitesAppartiennentAuProcessus(Processus processus, List<String> finalites) {
        if (finalites == null || finalites.isEmpty()) {
            throw new RuntimeException("Sélectionnez au moins une finalité du processus menacée par ce risque.");
        }
        finalites.forEach(f -> verifierFinaliteAppartientAuProcessus(processus, f));
    }

    /**
     * DGI : catégorie paramétrable. codeCategorie prioritaire ; à défaut,
     * l'ancien typeRisque est converti en la catégorie commune de même code.
     * Le champ typeRisque reste renseigné quand la catégorie en est issue.
     */
    private void appliquerCategorie(Risque risque, RisqueRequest request) {
        String code = request.getCodeCategorie() != null && !request.getCodeCategorie().isBlank()
                ? request.getCodeCategorie().trim()
                : request.getTypeRisque() != null ? request.getTypeRisque().name() : null;
        if (code == null) {
            throw new RuntimeException("La catégorie de risque est obligatoire.");
        }
        com.example.SIGR.entity.CategorieRisque categorie =
                risque.getCategorie() != null && risque.getCategorie().getCode().equals(code)
                        ? risque.getCategorie()
                        : categorieRisqueService.trouverPourRisque(code);
        risque.setCategorie(categorie);
        TypeRisque type = null;
        for (TypeRisque t : TypeRisque.values()) {
            if (t.name().equals(categorie.getCode())) type = t;
        }
        risque.setTypeRisque(type);
    }

    private void verifierFinaliteAppartientAuProcessus(Processus processus, String finalite) {

        List<String> finalitesDuProcessus = processus.getFinalite() == null
                ? List.of()
                : java.util.Arrays.stream(processus.getFinalite().split(";"))
                        .map(String::trim)
                        .filter(f -> !f.isEmpty())
                        .collect(Collectors.toList());

        boolean appartient = finalitesDuProcessus.stream()
                .anyMatch(f -> f.equalsIgnoreCase(finalite == null ? null : finalite.trim()));

        if (!appartient) {
            throw new RuntimeException(
                    "La finalité sélectionnée ne fait pas partie des finalités du processus " + processus.getCode()
            );
        }
    }

    /**
     * ================= CARTOGRAPHIE =================
     */
    private CartographieRisques getCartographie(
            String codeCartographie
    ) {

        if (codeCartographie == null
                || codeCartographie.isBlank()) {

            return null;
        }

        return cartographieRepository
                .findByCode(codeCartographie)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Cartographie introuvable : "
                                        + codeCartographie
                        )
                );
    }
}