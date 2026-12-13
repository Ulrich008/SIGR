package com.example.SIGR.services;

import com.example.SIGR.dto.response.CampagneActualisationResponse;
import com.example.SIGR.dto.response.CampagneActualisationResponse.Ligne;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.*;
import com.example.SIGR.security.SecurityUtils;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Campagnes semestrielles d'actualisation de la cartographie des risques
 * (observation INStaD n° 4).
 *
 * - Déclenchement semestriel : au début de chaque semestre, puis tous les
 *   15 jours tant qu'elle n'est pas lancée, le CMMR est invité à lancer la
 *   campagne du semestre.
 * - Lancement par le CMMR, la note du SGM étant l'élément
 *   déclencheur (pièce jointe obligatoire) ; les propriétaires des
 *   processus et les acteurs de la gestion des risques du ministère sont
 *   alertés (in-app et courriel).
 * - Suivi : un risque est « actualisé » dès qu'il a été évalué depuis le
 *   lancement ; rappels à J-7 et J-1, alerte au CMMR une fois le délai
 *   d'alerte (72 h) écoulé après l'échéance.
 * - Clôture : la cartographie est figée (historique des versions).
 */
@Service
public class CampagneActualisationService {

    private static final Logger log = LoggerFactory.getLogger(CampagneActualisationService.class);

    public static final List<String> PROFILS_PILOTAGE = List.of("SUPER_ADMIN", "CMMR");
    private static final long TAILLE_MAX_NOTE = 5L * 1024 * 1024;
    private static final Set<String> EXTENSIONS_NOTE = Set.of("pdf", "doc", "docx", "odt", "png", "jpg", "jpeg");
    /** Acteurs alertés au lancement, en plus des propriétaires de processus */
    private static final List<String> PROFILS_ALERTES = List.of("CORRESPONDANT_RISQUE", "MANAGER_RISQUE", "CCI", "RESPONSABLE_RISQUES");
    private static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CampagneActualisationRepository repository;
    private final CampagneVersionLigneRepository versionRepository;
    private final MinistereRepository ministereRepository;
    private final RisqueRepository risqueRepository;
    private final EvaluationRepository evaluationRepository;
    private final AgentRepository agentRepository;
    private final NotificationService notificationService;
    private final ParametreSystemeService parametres;

    public CampagneActualisationService(CampagneActualisationRepository repository,
                                        CampagneVersionLigneRepository versionRepository,
                                        MinistereRepository ministereRepository,
                                        RisqueRepository risqueRepository,
                                        EvaluationRepository evaluationRepository,
                                        AgentRepository agentRepository,
                                        NotificationService notificationService,
                                        ParametreSystemeService parametres) {
        this.parametres = parametres;
        this.repository = repository;
        this.versionRepository = versionRepository;
        this.ministereRepository = ministereRepository;
        this.risqueRepository = risqueRepository;
        this.evaluationRepository = evaluationRepository;
        this.agentRepository = agentRepository;
        this.notificationService = notificationService;
    }

    // ===================== LECTURE =====================

    @Transactional(readOnly = true)
    public List<CampagneActualisationResponse> lister() {
        return repository.findAllByOrderByAnneeDescSemestreDesc().stream()
                .map(c -> toResponse(c, lignes(c), false))
                .toList();
    }

    @Transactional(readOnly = true)
    public CampagneActualisationResponse obtenir(String code) {
        CampagneActualisation c = trouver(code);
        return toResponse(c, lignes(c), true);
    }

    /** Semestre courant et état de lancement, pour l'écran (bouton « Lancer ») */
    @Transactional(readOnly = true)
    public Map<String, Object> semestreCourant() {
        LocalDate auj = LocalDate.now();
        int semestre = semestre(auj);
        String codeMinistere = SecurityUtils.getCurrentMinistereCode();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("annee", auj.getYear());
        m.put("semestre", semestre);
        m.put("debut", debutSemestre(auj.getYear(), semestre));
        m.put("fin", debutSemestre(auj.getYear(), semestre).plusMonths(6).minusDays(1));
        m.put("lancee", codeMinistere != null
                && repository.existsByMinistere_CodeAndAnneeAndSemestre(codeMinistere, auj.getYear(), semestre));
        m.put("campagneEnCours", codeMinistere != null
                && repository.existsByMinistere_CodeAndStatut(codeMinistere, StatutCampagne.EN_COURS));
        return m;
    }

    @Transactional(readOnly = true)
    public CampagneActualisation note(String code) {
        CampagneActualisation c = trouver(code);
        c.getNote().getContenu(); // chargement avant la fin de la transaction
        return c;
    }

    // ===================== LANCEMENT =====================

    @Transactional
    public CampagneActualisationResponse lancer(Integer annee, Integer semestre, LocalDate dateLimite,
                                                String instructions, String noteReference,
                                                String codeMinistereDemande, MultipartFile fichier) {
        exigerPilotage();
        String codeMinistere = SecurityUtils.isSuperAdmin()
                ? vide(codeMinistereDemande)
                : SecurityUtils.getCurrentMinistereCode();
        if (codeMinistere == null) {
            throw new IllegalArgumentException("Précisez le ministère concerné par la campagne.");
        }
        Ministere ministere = ministereRepository.findByCode(codeMinistere)
                .orElseThrow(() -> new IllegalArgumentException("Ministère introuvable : " + codeMinistere));

        LocalDate auj = LocalDate.now();
        if (semestre == null || (semestre != 1 && semestre != 2)) {
            throw new IllegalArgumentException("Le semestre doit valoir 1 ou 2.");
        }
        if (annee == null) throw new IllegalArgumentException("L'année est obligatoire.");
        // Semestre courant ou suivant uniquement
        int indexDemande = annee * 2 + semestre - 1;
        int indexCourant = auj.getYear() * 2 + semestre(auj) - 1;
        if (indexDemande < indexCourant || indexDemande > indexCourant + 1) {
            throw new IllegalArgumentException("La campagne ne peut porter que sur le semestre en cours ou le suivant.");
        }
        if (dateLimite == null || !dateLimite.isAfter(auj)) {
            throw new IllegalArgumentException("La date limite d'actualisation doit être postérieure à aujourd'hui.");
        }
        if (repository.existsByMinistere_CodeAndStatut(codeMinistere, StatutCampagne.EN_COURS)) {
            throw new IllegalArgumentException("Une campagne est déjà en cours pour ce ministère : clôturez-la avant d'en lancer une nouvelle.");
        }
        if (repository.existsByMinistere_CodeAndAnneeAndSemestre(codeMinistere, annee, semestre)) {
            throw new IllegalArgumentException("La campagne du semestre " + semestre + " " + annee + " a déjà été lancée.");
        }
        controlerNote(fichier);

        byte[] contenu;
        try {
            contenu = fichier.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Lecture de la note du SGM impossible.");
        }

        CampagneActualisation c = new CampagneActualisation()
                .setCode("CAMP_" + codeMinistere + "_" + annee + "_S" + semestre)
                .setMinistere(ministere)
                .setAnnee(annee)
                .setSemestre(semestre)
                .setDateLancement(auj)
                .setDateLimite(dateLimite)
                .setInstructions(vide(instructions))
                .setNoteReference(vide(noteReference))
                .setNoteNomFichier(nomFichier(fichier))
                .setNoteTypeMime(fichier.getContentType() != null ? fichier.getContentType() : "application/octet-stream")
                .setNoteTaille(fichier.getSize())
                .setNote(new NoteCampagne().setContenu(contenu))
                .setStatut(StatutCampagne.EN_COURS);
        c = repository.save(c);

        // Alerte des propriétaires de risques et des acteurs du ministère
        List<Ligne> lignes = lignesCourantes(c);
        Set<Agent> destinataires = new LinkedHashSet<>(proprietaires(codeMinistere, null));
        for (String profil : PROFILS_ALERTES) {
            destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, profil));
        }
        String description = "Le CMMR a lancé la campagne semestrielle d'actualisation de la cartographie des risques ("
                + c.getLibelle() + "), sur la base de la note du SGM"
                + (c.getNoteReference() != null ? " n° " + c.getNoteReference() : "")
                + ". " + lignes.size() + " risque(s) à réévaluer avant le " + FR.format(dateLimite) + "."
                + (c.getInstructions() != null ? "\n\nInstructions : " + c.getInstructions() : "");
        int n = notificationService.notifierAgents(TypeNotification.CAMPAGNE_LANCEE,
                "Campagne d'actualisation de la cartographie — S" + semestre + " " + annee,
                description, c.getCode(), c.getLibelle(), SeveriteAlerte.HAUTE, destinataires, false);
        log.info("Campagne {} lancée, {} agent(s) alerté(s)", c.getCode(), n);

        return toResponse(c, lignes, true);
    }

    // ===================== CLÔTURE =====================

    @Transactional
    public CampagneActualisationResponse cloturer(String code) {
        exigerPilotage();
        CampagneActualisation c = trouver(code);
        if (c.getStatut() != StatutCampagne.EN_COURS) {
            throw new IllegalArgumentException("Cette campagne est déjà clôturée.");
        }
        // Version figée de la cartographie à la clôture
        List<Ligne> lignes = lignesCourantes(c);
        int ordre = 0;
        for (Ligne l : lignes) {
            versionRepository.save(new CampagneVersionLigne()
                    .setCampagne(c).setOrdre(ordre++)
                    .setCodeRisque(l.codeRisque()).setLibelleRisque(l.libelleRisque())
                    .setCodeProcessus(l.codeProcessus()).setLibelleProcessus(l.libelleProcessus())
                    .setCodeUnite(l.codeUnite()).setLibelleUnite(l.libelleUnite())
                    .setProprietaire(l.proprietaire()).setDateEvaluation(l.dateEvaluation())
                    .setScoreInherent(l.scoreInherent()).setScoreResiduel(l.scoreResiduel())
                    .setCriticite(l.criticite()).setActualise(l.actualise()));
        }
        c.setStatut(StatutCampagne.CLOTUREE)
                .setDateCloture(LocalDateTime.now())
                .setCloturePar(SecurityUtils.getCurrentUser());
        repository.save(c);

        long actualises = lignes.stream().filter(Ligne::actualise).count();
        String codeMinistere = c.getMinistere().getCode();
        Set<Agent> destinataires = new LinkedHashSet<>();
        for (String profil : List.of("CCI", "MANAGER_RISQUE", "RESPONSABLE_RISQUES")) {
            destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, profil));
        }
        notificationService.notifierAgents(TypeNotification.CAMPAGNE_CLOTUREE,
                "Campagne d'actualisation clôturée — S" + c.getSemestre() + " " + c.getAnnee(),
                "La campagne " + c.getLibelle() + " a été clôturée : " + actualises + " risque(s) actualisé(s) sur "
                        + lignes.size() + ". La version de la cartographie à cette date est conservée.",
                c.getCode(), c.getLibelle(), SeveriteAlerte.MOYENNE, destinataires, false);

        return toResponse(c, lignes, true);
    }

    // ===================== RAPPELS PLANIFIÉS =====================

    /** Appelé chaque jour par le planificateur */
    @Transactional
    public void executerRappels(LocalDate auj) {
        rappelerLancement(auj);
        for (CampagneActualisation c : repository.findByStatut(StatutCampagne.EN_COURS)) {
            relancer(c, auj);
        }
    }

    /** Début de semestre, puis tous les 15 jours : inviter le CMMR à lancer la campagne */
    private void rappelerLancement(LocalDate auj) {
        int annee = auj.getYear();
        int semestre = semestre(auj);
        long jour = ChronoUnit.DAYS.between(debutSemestre(annee, semestre), auj);
        // Alerte une fois le délai écoulé depuis le début du semestre, puis tous les 15 jours
        int delai = joursDelai();
        if (jour < delai || (jour - delai) % 15 != 0) return;
        String codeElement = "CAMP_" + annee + "_S" + semestre;
        for (Ministere m : ministereRepository.findAll()) {
            if (repository.existsByMinistere_CodeAndAnneeAndSemestre(m.getCode(), annee, semestre)) continue;
            List<Agent> cmmr = agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(m.getCode(), "CMMR");
            if (cmmr.isEmpty()) continue;
            notificationService.notifierAgents(TypeNotification.CAMPAGNE_A_LANCER,
                    "Campagne semestrielle d'actualisation à lancer — S" + semestre + " " + annee,
                    "La cartographie des risques doit être actualisée chaque semestre. La campagne du semestre "
                            + semestre + " " + annee + " n'est pas encore lancée : joignez la note du SGM pour la déclencher "
                            + "(menu Cartographie des risques > Campagnes d'actualisation).",
                    codeElement, "Actualisation S" + semestre + " " + annee, SeveriteAlerte.HAUTE, cmmr, true);
        }
    }

    /** Rappels J-7 et J-1, puis alerte au CMMR une fois le délai d'alerte écoulé après l'échéance */
    private void relancer(CampagneActualisation c, LocalDate auj) {
        long restants = ChronoUnit.DAYS.between(auj, c.getDateLimite());
        String codeMinistere = c.getMinistere().getCode();
        List<Ligne> enAttente = lignesCourantes(c).stream().filter(l -> !l.actualise()).toList();
        if (enAttente.isEmpty()) return;

        if (restants == 7 || restants == 1) {
            // Par destinataire : seulement ses propres risques en attente
            Map<Agent, List<Ligne>> parAgent = new LinkedHashMap<>();
            Set<String> unites = new HashSet<>();
            enAttente.forEach(l -> unites.add(l.codeUnite()));
            for (Risque r : risquesActifs(codeMinistere)) {
                Ligne l = enAttente.stream().filter(x -> x.codeRisque().equals(r.getCode())).findFirst().orElse(null);
                if (l == null) continue;
                Agent p = r.getProcessus() != null ? r.getProcessus().getProprietaire() : null;
                if (p != null && Boolean.TRUE.equals(p.getEnabled())) parAgent.computeIfAbsent(p, k -> new ArrayList<>()).add(l);
            }
            for (Agent corr : agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, "CORRESPONDANT_RISQUE")) {
                if (corr.getUnite() == null || !unites.contains(corr.getUnite().getCode())) continue;
                enAttente.stream().filter(l -> corr.getUnite().getCode().equals(l.codeUnite()))
                        .forEach(l -> parAgent.computeIfAbsent(corr, k -> new ArrayList<>()).add(l));
            }
            parAgent.forEach((agent, risques) -> notificationService.notifierAgents(TypeNotification.CAMPAGNE_RELANCE,
                    "Actualisation de la cartographie : échéance " + (restants == 1 ? "demain" : "dans 7 jours"),
                    risques.size() + " risque(s) dont vous avez la charge n'ont pas encore été réévalués dans le cadre de la campagne "
                            + c.getLibelle() + " (date limite : " + FR.format(c.getDateLimite()) + ") : "
                            + String.join(", ", risques.stream().map(Ligne::codeRisque).distinct().toList()) + ".",
                    c.getCode(), c.getLibelle(), SeveriteAlerte.HAUTE, List.of(agent), false));
        } else if (restants == -joursDelai()) {
            notificationService.notifierAgents(TypeNotification.CAMPAGNE_ECHUE,
                    "Campagne d'actualisation échue — S" + c.getSemestre() + " " + c.getAnnee(),
                    "La date limite de la campagne " + c.getLibelle() + " est dépassée : " + enAttente.size()
                            + " risque(s) n'ont pas été réévalués. Vous pouvez relancer les retardataires ou clôturer la campagne.",
                    c.getCode(), c.getLibelle(), SeveriteAlerte.CRITIQUE,
                    agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, "CMMR"), false);
        }
    }

    /** Délai d'alerte (72 h par défaut) exprimé en jours */
    private int joursDelai() {
        return (int) Math.max(1, Math.ceil(parametres.getInt(ParametreSystemeService.ALERTE_DELAI_HEURES) / 24.0));
    }

    // ===================== EXPORT EXCEL =====================

    @Transactional(readOnly = true)
    public byte[] exporterExcel(String code) {
        CampagneActualisation c = trouver(code);
        List<Ligne> lignes = lignes(c);
        CampagneActualisationResponse r = toResponse(c, lignes, false);

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("Campagne S" + c.getSemestre() + " " + c.getAnnee());
            sh.setDisplayGridlines(false);
            sh.getPrintSetup().setLandscape(true);
            sh.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
            sh.setFitToPage(true);
            sh.getPrintSetup().setFitWidth((short) 1);
            sh.getPrintSetup().setFitHeight((short) 0);

            String[] entetes = {"N°", "Code risque", "Risque", "Processus", "Structure", "Propriétaire",
                    "Dernière évaluation", "Score inhérent", "Score résiduel", "Criticité", "Actualisé"};
            int[] largeurs = {6, 16, 50, 36, 14, 26, 16, 12, 12, 13, 12};
            int nbCol = entetes.length;

            XSSFCellStyle titre = style(wb, null, "0F3D2E", 15, true, HorizontalAlignment.LEFT, false);
            XSSFCellStyle sousTitre = style(wb, null, "64748B", 10, false, HorizontalAlignment.LEFT, false);
            XSSFCellStyle bandeau = style(wb, "047857", "FFFFFF", 11, true, HorizontalAlignment.LEFT, false);
            XSSFCellStyle kpiLib = style(wb, "ECFDF5", "065F46", 9, true, HorizontalAlignment.CENTER, true);
            XSSFCellStyle kpiVal = style(wb, "ECFDF5", "0F3D2E", 14, true, HorizontalAlignment.CENTER, true);
            XSSFCellStyle entete = style(wb, "0F3D2E", "FFFFFF", 10, true, HorizontalAlignment.CENTER, true);
            XSSFCellStyle texte = style(wb, null, "1E293B", 10, false, HorizontalAlignment.LEFT, true);
            XSSFCellStyle texteAlt = style(wb, "F8FAFC", "1E293B", 10, false, HorizontalAlignment.LEFT, true);
            XSSFCellStyle centre = style(wb, null, "1E293B", 10, false, HorizontalAlignment.CENTER, true);
            XSSFCellStyle centreAlt = style(wb, "F8FAFC", "1E293B", 10, false, HorizontalAlignment.CENTER, true);
            Map<String, XSSFCellStyle> criticites = Map.of(
                    "Critique", style(wb, "FEE2E2", "B91C1C", 10, true, HorizontalAlignment.CENTER, true),
                    "Moyen", style(wb, "FEF3C7", "B45309", 10, true, HorizontalAlignment.CENTER, true),
                    "Faible", style(wb, "D1FAE5", "047857", 10, true, HorizontalAlignment.CENTER, true));
            XSSFCellStyle oui = style(wb, "D1FAE5", "047857", 10, true, HorizontalAlignment.CENTER, true);
            XSSFCellStyle non = style(wb, "FEE2E2", "B91C1C", 10, true, HorizontalAlignment.CENTER, true);

            int i = 0;
            cellule(sh, i, 0, "Campagne d'actualisation de la cartographie des risques — " + c.getLibelle(), titre);
            sh.getRow(i).setHeightInPoints(24);
            sh.addMergedRegion(new CellRangeAddress(i, i, 0, nbCol - 1));
            i++;
            cellule(sh, i, 0, (c.getMinistere().getNom() != null ? c.getMinistere().getNom() + " — " : "")
                    + "Généré le " + FR.format(LocalDate.now()) + " — SIGR", sousTitre);
            sh.addMergedRegion(new CellRangeAddress(i, i, 0, nbCol - 1));
            i += 2;

            cellule(sh, i, 0, (c.getStatut() == StatutCampagne.CLOTUREE
                    ? "Version figée à la clôture du " + FR.format(c.getDateCloture().toLocalDate())
                    : "Situation au " + FR.format(LocalDate.now()) + " (campagne en cours)")
                    + "   •   Lancée le " + FR.format(c.getDateLancement())
                    + "   •   Date limite : " + FR.format(c.getDateLimite())
                    + "   •   Note du SGM" + (c.getNoteReference() != null ? " n° " + c.getNoteReference() : "")
                    + " : " + c.getNoteNomFichier(), bandeau);
            for (int k = 1; k < nbCol; k++) cellule(sh, i, k, "", bandeau);
            sh.getRow(i).setHeightInPoints(20);
            sh.addMergedRegion(new CellRangeAddress(i, i, 0, nbCol - 1));
            i += 2;

            String[][] kpis = {
                    {"Risques à actualiser", String.valueOf(r.nbRisques())},
                    {"Risques actualisés", String.valueOf(r.nbActualises())},
                    {"Restant", String.valueOf(r.nbRisques() - r.nbActualises())},
                    {"Taux d'actualisation", r.tauxActualisation() + " %"}};
            int[][] plages = {{0, 2}, {3, 4}, {5, 6}, {7, 10}};
            for (int k = 0; k < kpis.length; k++) {
                for (int col = plages[k][0]; col <= plages[k][1]; col++) {
                    cellule(sh, i, col, col == plages[k][0] ? kpis[k][0] : "", kpiLib);
                    cellule(sh, i + 1, col, col == plages[k][0] ? kpis[k][1] : "", kpiVal);
                }
                if (plages[k][1] > plages[k][0]) {
                    sh.addMergedRegion(new CellRangeAddress(i, i, plages[k][0], plages[k][1]));
                    sh.addMergedRegion(new CellRangeAddress(i + 1, i + 1, plages[k][0], plages[k][1]));
                }
            }
            sh.getRow(i + 1).setHeightInPoints(26);
            i += 3;

            int ligneEntete = i;
            for (int k = 0; k < nbCol; k++) cellule(sh, i, k, entetes[k], entete);
            sh.getRow(i).setHeightInPoints(30);
            i++;

            int n = 1;
            for (Ligne l : lignes) {
                boolean alt = n % 2 == 0;
                XSSFCellStyle t = alt ? texteAlt : texte, ce = alt ? centreAlt : centre;
                cellule(sh, i, 0, String.valueOf(n++), ce);
                cellule(sh, i, 1, l.codeRisque(), ce);
                cellule(sh, i, 2, l.libelleRisque(), t);
                cellule(sh, i, 3, l.libelleProcessus(), t);
                cellule(sh, i, 4, l.codeUnite(), ce);
                cellule(sh, i, 5, l.proprietaire() != null ? l.proprietaire() : "—", t);
                cellule(sh, i, 6, l.dateEvaluation() != null ? FR.format(l.dateEvaluation()) : "—", ce);
                cellule(sh, i, 7, l.scoreInherent() != null ? l.scoreInherent() + " / 25" : "—", ce);
                cellule(sh, i, 8, l.scoreResiduel() != null ? l.scoreResiduel() + " / 25" : "—", ce);
                cellule(sh, i, 9, l.criticite(), criticites.getOrDefault(l.criticite(), ce));
                cellule(sh, i, 10, l.actualise() ? "Oui" : "Non", l.actualise() ? oui : non);
                i++;
            }
            if (!lignes.isEmpty()) {
                sh.setAutoFilter(new CellRangeAddress(ligneEntete, i - 1, 0, nbCol - 1));
            }
            sh.createFreezePane(0, ligneEntete + 1);
            for (int k = 0; k < nbCol; k++) sh.setColumnWidth(k, largeurs[k] * 256);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Génération du fichier Excel impossible", e);
        }
    }

    private static void cellule(Sheet sh, int ligne, int col, String valeur, CellStyle st) {
        Row row = sh.getRow(ligne) != null ? sh.getRow(ligne) : sh.createRow(ligne);
        Cell cell = row.createCell(col);
        cell.setCellValue(valeur != null ? valeur : "");
        cell.setCellStyle(st);
    }

    private static XSSFCellStyle style(XSSFWorkbook wb, String fond, String couleur, int taille, boolean gras,
                                       HorizontalAlignment align, boolean bordure) {
        XSSFCellStyle st = wb.createCellStyle();
        XSSFFont f = wb.createFont();
        f.setFontName("Calibri");
        f.setFontHeightInPoints((short) taille);
        f.setBold(gras);
        f.setColor(couleur(couleur));
        st.setFont(f);
        if (fond != null) {
            st.setFillForegroundColor(couleur(fond));
            st.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        st.setAlignment(align);
        st.setVerticalAlignment(VerticalAlignment.CENTER);
        st.setWrapText(true);
        if (bordure && align == HorizontalAlignment.LEFT) st.setIndention((short) 1);
        if (bordure) {
            XSSFColor gris = couleur("CBD5E1");
            st.setBorderTop(BorderStyle.THIN); st.setTopBorderColor(gris);
            st.setBorderBottom(BorderStyle.THIN); st.setBottomBorderColor(gris);
            st.setBorderLeft(BorderStyle.THIN); st.setLeftBorderColor(gris);
            st.setBorderRight(BorderStyle.THIN); st.setRightBorderColor(gris);
        }
        return st;
    }

    private static XSSFColor couleur(String rgb) {
        return new XSSFColor(new byte[]{
                (byte) Integer.parseInt(rgb.substring(0, 2), 16),
                (byte) Integer.parseInt(rgb.substring(2, 4), 16),
                (byte) Integer.parseInt(rgb.substring(4, 6), 16)}, null);
    }

    // ===================== CALCULS =====================

    /** Lignes de suivi : version figée si la campagne est clôturée, sinon état courant */
    private List<Ligne> lignes(CampagneActualisation c) {
        if (c.getStatut() == StatutCampagne.CLOTUREE) {
            return versionRepository.findByCampagneOrderByOrdreAsc(c).stream()
                    .map(v -> new Ligne(v.getCodeRisque(), v.getLibelleRisque(), v.getCodeProcessus(),
                            v.getLibelleProcessus(), v.getCodeUnite(), v.getLibelleUnite(), v.getProprietaire(),
                            v.getDateEvaluation(), v.getScoreInherent(), v.getScoreResiduel(), v.getCriticite(),
                            Boolean.TRUE.equals(v.getActualise())))
                    .toList();
        }
        return lignesCourantes(c);
    }

    /**
     * Un risque est actualisé s'il a fait l'objet d'une évaluation depuis le
     * lancement de la campagne. Ordre : non actualisés d'abord, puis par
     * criticité résiduelle décroissante.
     */
    private List<Ligne> lignesCourantes(CampagneActualisation c) {
        List<Ligne> lignes = new ArrayList<>();
        // Instant exact du lancement : une évaluation faite plus tôt le même jour ne compte pas
        LocalDateTime lancement = c.getCreatedAt() != null ? c.getCreatedAt() : c.getDateLancement().atStartOfDay();
        for (Risque r : risquesActifs(c.getMinistere().getCode())) {
            Evaluation e = evaluationRepository.findFirstByRisqueOrderByCreatedAtDesc(r).orElse(null);
            LocalDate dateEval = e != null && e.getCreatedAt() != null ? e.getCreatedAt().toLocalDate() : null;
            Processus p = r.getProcessus();
            UniteAdministrative ua = p != null ? p.getUnite() : null;
            Agent prop = p != null ? p.getProprietaire() : null;
            lignes.add(new Ligne(
                    r.getCode(), r.getLibelle(),
                    p != null ? p.getCode() : null, p != null ? p.getLibelle() : null,
                    ua != null ? ua.getCode() : null, ua != null ? ua.getLibelle() : null,
                    prop != null ? nomAgent(prop) : null,
                    dateEval,
                    e != null ? e.getScoreInherent() : null,
                    e != null ? e.getScoreResiduel() : null,
                    e != null ? RepertoireProcessusService.libelleCriticite(e.getRangPriorite()) : "Non évalué",
                    e != null && e.getCreatedAt() != null && !e.getCreatedAt().isBefore(lancement)));
        }
        lignes.sort(Comparator.comparing(Ligne::actualise)
                .thenComparing(l -> l.scoreResiduel() == null ? -1 : l.scoreResiduel(), Comparator.reverseOrder())
                .thenComparing(Ligne::codeRisque));
        return lignes;
    }

    private List<Risque> risquesActifs(String codeMinistere) {
        return risqueRepository.findByProcessus_Unite_Ministere_Code(codeMinistere).stream()
                .filter(r -> r.getStatut() != StatutRisque.CLOTURE && r.getStatut() != StatutRisque.SUPPRIME)
                .toList();
    }

    /** Propriétaires (actifs) des processus portant au moins un risque actif */
    private Set<Agent> proprietaires(String codeMinistere, Set<String> codesRisques) {
        Set<Agent> agents = new LinkedHashSet<>();
        for (Risque r : risquesActifs(codeMinistere)) {
            if (codesRisques != null && !codesRisques.contains(r.getCode())) continue;
            Agent p = r.getProcessus() != null ? r.getProcessus().getProprietaire() : null;
            if (p != null && Boolean.TRUE.equals(p.getEnabled())) agents.add(p);
        }
        return agents;
    }

    private CampagneActualisationResponse toResponse(CampagneActualisation c, List<Ligne> lignes, boolean avecLignes) {
        int nb = lignes.size();
        int actualises = (int) lignes.stream().filter(Ligne::actualise).count();
        Long jours = c.getStatut() == StatutCampagne.EN_COURS
                ? ChronoUnit.DAYS.between(LocalDate.now(), c.getDateLimite()) : null;
        return new CampagneActualisationResponse(
                c.getCode(), c.getMinistere().getCode(), c.getMinistere().getNom(),
                c.getAnnee(), c.getSemestre(), c.getLibelle(),
                c.getDateLancement(), c.getDateLimite(), c.getInstructions(), c.getStatut().name(),
                c.getNoteReference(), c.getNoteNomFichier(), c.getNoteTaille(),
                c.getCreatedBy(), c.getDateCloture(), c.getCloturePar(),
                nb, actualises, nb == 0 ? 0 : Math.round(actualises * 100f / nb),
                jours, avecLignes ? lignes : null);
    }

    // ===================== OUTILS =====================

    static int semestre(LocalDate d) {
        return d.getMonthValue() <= 6 ? 1 : 2;
    }

    static LocalDate debutSemestre(int annee, int semestre) {
        return LocalDate.of(annee, semestre == 1 ? 1 : 7, 1);
    }

    private CampagneActualisation trouver(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Campagne introuvable : " + code));
    }

    private void exigerPilotage() {
        if (PROFILS_PILOTAGE.stream().noneMatch(SecurityUtils::hasAuthority)) {
            throw new AccessDeniedException("Seul le CMMR peut lancer ou clôturer une campagne d'actualisation.");
        }
    }

    private void controlerNote(MultipartFile f) {
        if (f == null || f.isEmpty()) {
            throw new IllegalArgumentException("La note du SGM est obligatoire : c'est l'élément déclencheur de la campagne.");
        }
        if (f.getSize() > TAILLE_MAX_NOTE) {
            throw new IllegalArgumentException("La note du SGM ne doit pas dépasser 5 Mo.");
        }
        String nom = nomFichier(f);
        String ext = nom.contains(".") ? nom.substring(nom.lastIndexOf('.') + 1).toLowerCase() : "";
        if (!EXTENSIONS_NOTE.contains(ext)) {
            throw new IllegalArgumentException("Format de note non accepté : PDF, Word (doc, docx, odt) ou image (png, jpg).");
        }
    }

    private static String nomFichier(MultipartFile f) {
        String nom = f.getOriginalFilename();
        if (nom == null || nom.isBlank()) return "note_sgm";
        nom = nom.replace('\\', '/');
        return nom.substring(nom.lastIndexOf('/') + 1);
    }

    private static String nomAgent(Agent a) {
        String n = ((a.getNom() != null ? a.getNom() : "") + " " + (a.getPrenoms() != null ? a.getPrenoms() : "")).trim();
        return n.isEmpty() ? a.getMatricule() : n;
    }

    private static String vide(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
