package com.example.SIGR.services;

import com.example.SIGR.dto.request.ActionRequest;
import com.example.SIGR.dto.request.PlanMitigationRequest;
import com.example.SIGR.dto.request.ProcessusRequest;
import com.example.SIGR.dto.request.RecommandationExterneRequest;
import com.example.SIGR.entity.PrioriteRecommandation;
import com.example.SIGR.entity.SourceRecommandation;
import com.example.SIGR.dto.request.RisqueRequest;
import com.example.SIGR.dto.response.CategorieRisqueResponse;
import com.example.SIGR.dto.response.ImportRapportResponse;
import com.example.SIGR.dto.response.ImportRapportResponse.Anomalie;
import com.example.SIGR.entity.StatutAction;
import com.example.SIGR.entity.StrategieRisque;
import com.example.SIGR.entity.TypeProcessus;
import com.example.SIGR.security.SecurityUtils;
import com.example.SIGR.util.ExcelImportUtils;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;

/**
 * DGI (observations transversales) : import de données existantes depuis
 * des modèles Excel normalisés (processus, risques / cartographie, plans
 * de mitigation, actions). Chaque ligne passe par les mêmes contrôles que
 * la saisie (champs obligatoires, doublons, rattachement aux processus et
 * catégories existants). L'import est « tout ou rien » : l'analyse
 * (simulation) produit le rapport des anomalies sans rien enregistrer, et
 * l'import réel n'enregistre que si aucune anomalie n'est détectée.
 */
@Service
public class ImportDonneesService {

    public enum TypeImport {
        PROCESSUS("Processus", List.of("SUPER_ADMIN", "MANAGER_RISQUE", "CORRESPONDANT_RISQUE")),
        RISQUES("Risques", List.of("SUPER_ADMIN", "MANAGER_RISQUE", "CORRESPONDANT_RISQUE")),
        PLANS_MITIGATION("Plans de mitigation", List.of("SUPER_ADMIN", "MANAGER_RISQUE", "CORRESPONDANT_RISQUE", "RESPONSABLE_ACTION")),
        ACTIONS("Actions de mitigation", List.of("SUPER_ADMIN", "MANAGER_RISQUE", "CORRESPONDANT_RISQUE", "RESPONSABLE_ACTION")),
        // INStaD n° 9 : recommandations issues d'autres périmètres
        RECO_AUDIT_EXTERNE("Recommandations Audit externe", RecommandationExterneService.PROFILS_GESTION),
        RECO_IGFR("Recommandations IGFR", RecommandationExterneService.PROFILS_GESTION),
        RECO_IGF("Recommandations IGF", RecommandationExterneService.PROFILS_GESTION),
        RECO_COUR_DES_COMPTES("Recommandations Cour des comptes", RecommandationExterneService.PROFILS_GESTION),
        RECO_PTF("Recommandations PTF", RecommandationExterneService.PROFILS_GESTION);

        final String libelle;
        final List<String> autorites;

        /** Source des recommandations externes, null pour les autres imports */
        SourceRecommandation source() {
            return switch (this) {
                case RECO_AUDIT_EXTERNE -> SourceRecommandation.AUDIT_EXTERNE;
                case RECO_IGFR -> SourceRecommandation.IGFR;
                case RECO_IGF -> SourceRecommandation.IGF;
                case RECO_COUR_DES_COMPTES -> SourceRecommandation.COUR_DES_COMPTES;
                case RECO_PTF -> SourceRecommandation.PTF;
                default -> null;
            };
        }

        TypeImport(String libelle, List<String> autorites) {
            this.libelle = libelle;
            this.autorites = autorites;
        }
    }

    /** Colonne d'un modèle : libellé d'en-tête, obligatoire, aide, exemple */
    private record Colonne(String nom, boolean obligatoire, String aide, String exemple) {}

    private static final Map<TypeImport, List<Colonne>> COLONNES = new EnumMap<>(TypeImport.class);

    static {
        COLONNES.put(TypeImport.PROCESSUS, List.of(
                new Colonne("Libellé", true, "200 caractères maximum, unique", "Recouvrement des recettes fiscales"),
                new Colonne("Finalités", true, "Plusieurs finalités séparées par « ; »", "Mobiliser les recettes; Assurer l'équité fiscale"),
                new Colonne("Type de processus", true, "METIER, SUPPORT ou PILOTAGE", "METIER"),
                new Colonne("Code unité administrative", true, "Code d'une unité existante (voir l'onglet Référentiels)", "DGI"),
                new Colonne("Matricule du pilote", true, "Matricule d'un agent de profil Pilote", "AGT001")
        ));
        COLONNES.put(TypeImport.RISQUES, List.of(
                new Colonne("Code processus", true, "Code d'un processus existant", "P_DGI001"),
                new Colonne("Libellé", true, "200 caractères maximum, unique", "Fraude à la TVA"),
                new Colonne("Catégorie", true, "Code ou libellé d'une catégorie active (voir l'onglet Référentiels)", "OPERATIONNEL"),
                new Colonne("Finalités menacées", true, "Finalités du processus, séparées par « ; »", "Mobiliser les recettes"),
                new Colonne("Date d'identification", true, "jj/mm/aaaa", "15/01/2026"),
                new Colonne("Description", false, "Nature du risque", "Minoration volontaire du chiffre d'affaires déclaré"),
                new Colonne("Causes probables", true, "Séparées par « ; »", "Contrôles insuffisants; Recoupements absents"),
                new Colonne("Conséquences probables", true, "Séparées par « ; »", "Perte de recettes"),
                new Colonne("Facteurs déclencheurs", false, "Séparés par « ; »", "Période de déclaration"),
                new Colonne("Bonnes pratiques de prévention", false, "Séparées par « ; » (au moins une prévention ou protection)", "Recoupement des déclarations"),
                new Colonne("Bonnes pratiques de protection", false, "Séparées par « ; »", "Contrôle sur pièces"),
                new Colonne("Stratégie", false, "TRAITER, TRANSFERER, TOLERER ou TERMINER", "TRAITER")
        ));
        COLONNES.put(TypeImport.PLANS_MITIGATION, List.of(
                new Colonne("Libellé", true, "200 caractères maximum", "Plan de lutte contre la fraude à la TVA"),
                new Colonne("Description", false, "", ""),
                new Colonne("Date de création", true, "jj/mm/aaaa", "01/02/2026"),
                new Colonne("Codes des risques", true, "Codes de risques existants, séparés par « ; »", "R_DGI001")
        ));
        COLONNES.put(TypeImport.ACTIONS, List.of(
                new Colonne("Code plan de mitigation", true, "Code d'un plan existant", "PM_001"),
                new Colonne("Code risque", true, "Risque couvert par ce plan", "R_DGI001"),
                new Colonne("Libellés de l'action", true, "Un ou plusieurs libellés séparés par « ; »", "Mettre en place le recoupement automatique"),
                new Colonne("Bonne pratique", true, "Bonne pratique du risque visée par l'action", "Recoupement des déclarations"),
                new Colonne("Date de début", true, "jj/mm/aaaa", "01/03/2026"),
                new Colonne("Date de fin", true, "jj/mm/aaaa", "30/06/2026"),
                new Colonne("Matricule du responsable", true, "Agent rattaché à une unité", "AGT002"),
                new Colonne("Statut", false, "EN_COURS (défaut), TERMINEE, EN_RETARD, ANNULEE", "EN_COURS"),
                new Colonne("Coût estimatif (FCFA)", false, "Nombre", "5000000"),
                new Colonne("Inscrit au PTAR", false, "OUI ou NON", "NON")
        ));
        List<Colonne> recommandations = List.of(
                new Colonne("Référence", false, "Numéro de la recommandation dans le rapport", "R-12"),
                new Colonne("Mission / rapport", true, "Intitulé de la mission ou du rapport d'origine", "Audit des comptes 2025"),
                new Colonne("Date du rapport", false, "jj/mm/aaaa", "15/03/2026"),
                new Colonne("Constat", false, "2000 caractères maximum", "Absence de rapprochement bancaire mensuel"),
                new Colonne("Recommandation", true, "2000 caractères maximum", "Procéder au rapprochement bancaire chaque mois"),
                new Colonne("Priorité", true, "HAUTE, MOYENNE ou FAIBLE", "HAUTE"),
                new Colonne("Code structure", true, "Code de l'unité chargée de la mise en œuvre (voir l'onglet Référentiels)", "DGB"),
                new Colonne("Responsable", false, "Nom ou fonction du responsable", "Directeur financier"),
                new Colonne("Échéance", false, "jj/mm/aaaa", "30/09/2026")
        );
        for (TypeImport t : TypeImport.values()) {
            if (t.source() != null) COLONNES.put(t, recommandations);
        }
    }

    private final ProcessusService processusService;
    private final RisqueService risqueService;
    private final PlanMitigationService planService;
    private final ActionService actionService;
    private final CategorieRisqueService categorieService;
    private final Validator validator;
    private final TransactionTemplate transaction;
    private final RecommandationExterneService recommandationService;
    private final com.example.SIGR.repository.UniteAdministrativeRepository uniteRepository;

    public ImportDonneesService(ProcessusService processusService, RisqueService risqueService,
                                PlanMitigationService planService, ActionService actionService,
                                CategorieRisqueService categorieService, Validator validator,
                                PlatformTransactionManager transactionManager,
                                RecommandationExterneService recommandationService,
                                com.example.SIGR.repository.UniteAdministrativeRepository uniteRepository) {
        this.recommandationService = recommandationService;
        this.uniteRepository = uniteRepository;
        this.processusService = processusService;
        this.risqueService = risqueService;
        this.planService = planService;
        this.actionService = actionService;
        this.categorieService = categorieService;
        this.validator = validator;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    // ================= IMPORT =================

    public ImportRapportResponse importer(TypeImport type, MultipartFile fichier, boolean simulation) {
        verifierDroit(type);
        if (fichier == null || fichier.isEmpty()) {
            throw new RuntimeException("Aucun fichier reçu.");
        }
        String nom = Optional.ofNullable(fichier.getOriginalFilename()).orElse("").toLowerCase();
        List<String[]> lignes;
        try (InputStream in = fichier.getInputStream()) {
            lignes = nom.endsWith(".csv") ? lireCsv(in) : lireExcel(in);
        } catch (IOException | RuntimeException e) {
            throw new RuntimeException("Impossible de lire le fichier : utilisez le modèle Excel (.xlsx) ou un CSV (séparateur « ; »). "
                    + (e.getMessage() != null ? e.getMessage() : ""));
        }
        if (lignes.isEmpty()) {
            throw new RuntimeException("Le fichier ne contient aucune ligne de données.");
        }
        verifierEntetes(type, lignes.get(0));

        List<Colonne> colonnes = COLONNES.get(type);
        List<Anomalie> anomalies = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        int[] compteurs = new int[2]; // total, valides

        transaction.executeWithoutResult(status -> {
            Map<String, String> categoriesParLibelle = type == TypeImport.RISQUES ? indexCategories() : Map.of();
            Set<String> libellesVus = new HashSet<>();
            for (int i = 1; i < lignes.size(); i++) {
                String[] cellules = lignes.get(i);
                if (Arrays.stream(cellules).allMatch(c -> c == null || c.isBlank())) continue;
                int numero = i + 1;
                compteurs[0]++;
                List<Anomalie> anomaliesLigne = new ArrayList<>();
                Lecteur l = new Lecteur(cellules, colonnes, numero, anomaliesLigne);

                // Champs obligatoires
                for (int c = 0; c < colonnes.size(); c++) {
                    if (colonnes.get(c).obligatoire() && l.texte(c) == null) {
                        anomaliesLigne.add(new Anomalie(numero, colonnes.get(c).nom(), "Valeur obligatoire manquante"));
                    }
                }
                // Doublons dans le fichier (libellé)
                int colLibelle = type == TypeImport.RISQUES ? 1 : type == TypeImport.ACTIONS ? -1
                        : type.source() != null ? 4 : 0;
                if (colLibelle >= 0 && l.texte(colLibelle) != null
                        && !libellesVus.add(normaliser(l.texte(colLibelle)))) {
                    anomaliesLigne.add(new Anomalie(numero, colonnes.get(colLibelle).nom(), "Libellé en double dans le fichier"));
                }
                if (anomaliesLigne.isEmpty()) {
                    try {
                        Object requete = construire(type, l, categoriesParLibelle);
                        if (anomaliesLigne.isEmpty()) {
                            Set<ConstraintViolation<Object>> violations = validator.validate(requete);
                            if (!violations.isEmpty()) {
                                violations.forEach(v -> anomaliesLigne.add(new Anomalie(numero, null, v.getMessage())));
                            } else {
                                codes.add(creer(type, requete));
                            }
                        }
                    } catch (RuntimeException e) {
                        anomaliesLigne.add(new Anomalie(numero, null,
                                e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                    }
                }
                if (anomaliesLigne.isEmpty()) compteurs[1]++;
                anomalies.addAll(anomaliesLigne);
            }
            if (simulation || !anomalies.isEmpty()) {
                status.setRollbackOnly();
            }
        });

        boolean enregistre = !simulation && anomalies.isEmpty();
        return new ImportRapportResponse(type.name(), simulation, compteurs[0], compteurs[1],
                enregistre ? codes.size() : 0, anomalies, enregistre ? codes : List.of());
    }

    // ================= CONSTRUCTION DES REQUÊTES =================

    private Object construire(TypeImport type, Lecteur l, Map<String, String> categories) {
        if (type.source() != null) {
            return new RecommandationExterneRequest()
                    .setSource(type.source())
                    .setReference(l.texte(0))
                    .setMission(l.texte(1))
                    .setDateRapport(l.date(2))
                    .setConstat(l.texte(3))
                    .setRecommandation(l.texte(4))
                    .setPriorite(l.enumeration(5, PrioriteRecommandation.class))
                    .setCodeUnite(l.texte(6))
                    .setResponsable(l.texte(7))
                    .setEcheance(l.date(8));
        }
        return switch (type) {
            case PROCESSUS -> new ProcessusRequest()
                    .setLibelle(l.texte(0))
                    .setFinalite(String.join("; ", l.liste(1)))
                    .setTypeProcessus(l.enumeration(2, TypeProcessus.class))
                    .setIdUnite(l.texte(3))
                    .setIdProprietaire(l.texte(4));
            case RISQUES -> {
                List<String> bonnes = new ArrayList<>();
                l.liste(9).forEach(b -> bonnes.add("[Prévention] " + b));
                l.liste(10).forEach(b -> bonnes.add("[Protection] " + b));
                if (bonnes.isEmpty()) l.anomalie(9, "Au moins une bonne pratique (prévention ou protection) est requise");
                String categorie = l.texte(2) == null ? null : categories.get(normaliser(l.texte(2)));
                if (l.texte(2) != null && categorie == null) {
                    l.anomalie(2, "Catégorie inconnue ou désactivée : " + l.texte(2));
                }
                yield new RisqueRequest()
                        .setCodeProcessus(l.texte(0))
                        .setLibelle(l.texte(1))
                        .setCodeCategorie(categorie)
                        .setFinalites(l.liste(3))
                        .setDateIdentification(l.date(4))
                        .setDescription(l.texte(5))
                        .setCauseProbable(l.liste(6))
                        .setConsequenceProbable(l.liste(7))
                        .setFacteursDeclencheurs(l.liste(8))
                        .setBonnesPratiques(bonnes)
                        .setStrategieRisque(l.texte(11) == null ? null : l.enumeration(11, StrategieRisque.class));
            }
            case PLANS_MITIGATION -> {
                PlanMitigationRequest r = new PlanMitigationRequest()
                        .setDescription(l.texte(1))
                        .setDateCreation(l.date(2))
                        .setCodesRisques(l.liste(3));
                r.setLibelle(l.texte(0));
                yield r;
            }
            default -> throw new IllegalStateException("Type d'import non géré : " + type);
            case ACTIONS -> new ActionRequest()
                    .setCodePlan(l.texte(0))
                    .setCodeRisque(l.texte(1))
                    .setLibelles(l.liste(2))
                    .setBonnePratique(l.texte(3))
                    .setDateDebut(l.date(4))
                    .setDateFin(l.date(5))
                    .setMatriculeResponsable(l.texte(6))
                    .setStatut(l.texte(7) == null ? StatutAction.EN_COURS : l.enumeration(7, StatutAction.class))
                    .setCoutEstimatif(l.nombre(8))
                    .setInscritPta(l.ouiNon(9));
        };
    }

    private String creer(TypeImport type, Object requete) {
        return switch (type) {
            case PROCESSUS -> processusService.create((ProcessusRequest) requete).getCode();
            case RISQUES -> risqueService.create((RisqueRequest) requete).getCode();
            case PLANS_MITIGATION -> planService.create((PlanMitigationRequest) requete).getCode();
            case ACTIONS -> actionService.create((ActionRequest) requete).getCode();
            default -> recommandationService.creer((RecommandationExterneRequest) requete).code();
        };
    }

    /** Catégories actives indexées par code et par libellé normalisés */
    private Map<String, String> indexCategories() {
        Map<String, String> index = new HashMap<>();
        for (CategorieRisqueResponse c : categorieService.lister(true)) {
            index.put(normaliser(c.code()), c.code());
            index.put(normaliser(c.libelle()), c.code());
        }
        return index;
    }

    // ================= MODÈLES =================

    public byte[] modele(TypeImport type) {
        verifierDroit(type);
        List<Colonne> colonnes = COLONNES.get(type);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle entete = styleEntete(wb, IndexedColors.DARK_GREEN);
            CellStyle enteteFacultatif = styleEntete(wb, IndexedColors.GREY_50_PERCENT);

            Sheet donnees = wb.createSheet(type.libelle);
            Row h = donnees.createRow(0);
            Row ex = donnees.createRow(1);
            for (int c = 0; c < colonnes.size(); c++) {
                Colonne col = colonnes.get(c);
                Cell cell = h.createCell(c);
                cell.setCellValue(col.nom() + (col.obligatoire() ? " *" : ""));
                cell.setCellStyle(col.obligatoire() ? entete : enteteFacultatif);
                ex.createCell(c).setCellValue(col.exemple());
                donnees.setColumnWidth(c, 28 * 256);
            }
            donnees.createFreezePane(0, 1);

            Sheet aide = wb.createSheet("Aide");
            Row ah = aide.createRow(0);
            String[] titres = {"Colonne", "Obligatoire", "Format attendu"};
            for (int c = 0; c < titres.length; c++) {
                Cell cell = ah.createCell(c);
                cell.setCellValue(titres[c]);
                cell.setCellStyle(entete);
            }
            for (int i = 0; i < colonnes.size(); i++) {
                Row r = aide.createRow(i + 1);
                r.createCell(0).setCellValue(colonnes.get(i).nom());
                r.createCell(1).setCellValue(colonnes.get(i).obligatoire() ? "Oui" : "Non");
                r.createCell(2).setCellValue(colonnes.get(i).aide());
            }
            int n = colonnes.size() + 2;
            aide.createRow(n++).createCell(0).setCellValue("Remplacez la ligne d'exemple par vos données. Les colonnes marquées * sont obligatoires.");
            aide.createRow(n++).createCell(0).setCellValue("L'analyse contrôle tout le fichier avant enregistrement : rien n'est importé tant qu'une anomalie subsiste.");
            aide.setColumnWidth(0, 32 * 256);
            aide.setColumnWidth(1, 12 * 256);
            aide.setColumnWidth(2, 70 * 256);

            if (type.source() != null) {
                Sheet ref = wb.createSheet("Référentiels");
                Row rh = ref.createRow(0);
                String[] tr = {"Code structure", "Libellé de la structure"};
                for (int c = 0; c < tr.length; c++) {
                    Cell cell = rh.createCell(c);
                    cell.setCellValue(tr[c]);
                    cell.setCellStyle(entete);
                }
                int i = 1;
                for (com.example.SIGR.entity.UniteAdministrative ua : uniteRepository.findAll().stream()
                        .sorted(Comparator.comparing(com.example.SIGR.entity.UniteAdministrative::getCode)).toList()) {
                    Row r = ref.createRow(i++);
                    r.createCell(0).setCellValue(ua.getCode());
                    r.createCell(1).setCellValue(ua.getLibelle());
                }
                ref.setColumnWidth(0, 22 * 256);
                ref.setColumnWidth(1, 55 * 256);
            }

            if (type == TypeImport.RISQUES) {
                Sheet ref = wb.createSheet("Référentiels");
                Row rh = ref.createRow(0);
                for (int c = 0; c < 2; c++) {
                    Cell cell = rh.createCell(c);
                    cell.setCellValue(c == 0 ? "Code catégorie" : "Libellé catégorie");
                    cell.setCellStyle(entete);
                }
                int i = 1;
                for (CategorieRisqueResponse cat : categorieService.lister(true)) {
                    Row r = ref.createRow(i++);
                    r.createCell(0).setCellValue(cat.code());
                    r.createCell(1).setCellValue(cat.libelle());
                }
                ref.setColumnWidth(0, 30 * 256);
                ref.setColumnWidth(1, 45 * 256);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Impossible de générer le modèle : " + e.getMessage());
        }
    }

    private static CellStyle styleEntete(Workbook wb, IndexedColors couleur) {
        Font f = wb.createFont();
        f.setBold(true);
        f.setColor(IndexedColors.WHITE.getIndex());
        CellStyle s = wb.createCellStyle();
        s.setFont(f);
        s.setFillForegroundColor(couleur.getIndex());
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.setWrapText(true);
        return s;
    }

    // ================= LECTURE DES FICHIERS =================

    private static List<String[]> lireExcel(InputStream in) throws IOException {
        List<String[]> lignes = new ArrayList<>();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            Row entete = sheet.getRow(0);
            int nb = entete == null ? 0 : Math.max(0, entete.getLastCellNum());
            for (int i = 0; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                String[] cellules = new String[nb];
                for (int c = 0; c < nb; c++) {
                    if (row != null && row.getCell(c) != null && row.getCell(c).getCellType() == CellType.NUMERIC
                            && DateUtil.isCellDateFormatted(row.getCell(c))) {
                        java.time.LocalDate d = row.getCell(c).getLocalDateTimeCellValue().toLocalDate();
                        cellules[c] = String.format("%02d/%02d/%04d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
                    } else {
                        cellules[c] = ExcelImportUtils.getString(row, c);
                    }
                }
                lignes.add(cellules);
            }
        }
        return lignes;
    }

    /** CSV au séparateur « ; » (export Excel français), guillemets gérés */
    private static List<String[]> lireCsv(InputStream in) throws IOException {
        String contenu = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (contenu.startsWith("﻿")) contenu = contenu.substring(1);
        List<String[]> lignes = new ArrayList<>();
        List<String> courante = new ArrayList<>();
        StringBuilder champ = new StringBuilder();
        boolean guillemets = false;
        for (int i = 0; i < contenu.length(); i++) {
            char ch = contenu.charAt(i);
            if (guillemets) {
                if (ch == '"' && i + 1 < contenu.length() && contenu.charAt(i + 1) == '"') { champ.append('"'); i++; }
                else if (ch == '"') guillemets = false;
                else champ.append(ch);
            } else if (ch == '"') {
                guillemets = true;
            } else if (ch == ';') {
                courante.add(champ.toString().trim()); champ.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < contenu.length() && contenu.charAt(i + 1) == '\n') i++;
                courante.add(champ.toString().trim()); champ.setLength(0);
                lignes.add(courante.stream().map(v -> v.isEmpty() ? null : v).toArray(String[]::new));
                courante = new ArrayList<>();
            } else {
                champ.append(ch);
            }
        }
        if (champ.length() > 0 || !courante.isEmpty()) {
            courante.add(champ.toString().trim());
            lignes.add(courante.stream().map(v -> v.isEmpty() ? null : v).toArray(String[]::new));
        }
        return lignes;
    }

    private static void verifierEntetes(TypeImport type, String[] entete) {
        List<Colonne> colonnes = COLONNES.get(type);
        for (int c = 0; c < colonnes.size(); c++) {
            String attendu = normaliser(colonnes.get(c).nom());
            String recu = c < entete.length && entete[c] != null ? normaliser(entete[c].replace("*", "")) : "";
            // Modèles téléchargés avant le renommage PTA -> PTAR : toujours acceptés
            if (recu.equals(normaliser("Inscrit au PTA"))) recu = normaliser("Inscrit au PTAR");
            if (!recu.equals(attendu)) {
                throw new RuntimeException("Le fichier ne correspond pas au modèle « " + type.libelle + " » : colonne "
                        + (c + 1) + " attendue « " + colonnes.get(c).nom() + " », trouvée « "
                        + (c < entete.length && entete[c] != null ? entete[c] : "") + " ». Téléchargez le modèle depuis l'application.");
            }
        }
    }

    private static void verifierDroit(TypeImport type) {
        if (type.autorites.stream().noneMatch(SecurityUtils::hasAuthority)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Votre profil ne permet pas d'importer : " + type.libelle);
        }
    }

    static String normaliser(String v) {
        if (v == null) return "";
        return Normalizer.normalize(v, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** Lecture typée d'une ligne, chaque erreur de format devient une anomalie */
    private static final class Lecteur {
        private final String[] cellules;
        private final List<Colonne> colonnes;
        private final int numero;
        private final List<Anomalie> anomalies;

        Lecteur(String[] cellules, List<Colonne> colonnes, int numero, List<Anomalie> anomalies) {
            this.cellules = cellules;
            this.colonnes = colonnes;
            this.numero = numero;
            this.anomalies = anomalies;
        }

        void anomalie(int c, String message) {
            anomalies.add(new Anomalie(numero, colonnes.get(c).nom(), message));
        }

        String texte(int c) {
            if (c >= cellules.length || cellules[c] == null) return null;
            String v = cellules[c].trim();
            return v.isEmpty() ? null : v;
        }

        List<String> liste(int c) {
            String v = texte(c);
            if (v == null) return new ArrayList<>();
            return Arrays.stream(v.split("[;\\n]")).map(String::trim).filter(x -> !x.isEmpty()).distinct()
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        }

        java.time.LocalDate date(int c) {
            String v = texte(c);
            if (v == null) return null;
            try {
                return java.time.LocalDate.parse(v, java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy"));
            } catch (Exception e) {
                try {
                    return java.time.LocalDate.parse(v);
                } catch (Exception e2) {
                    anomalie(c, "Date invalide « " + v + " » (format attendu jj/mm/aaaa)");
                    return null;
                }
            }
        }

        BigDecimal nombre(int c) {
            String v = texte(c);
            if (v == null) return null;
            try {
                return new BigDecimal(v.replace(" ", "").replace(" ", "").replace(",", "."));
            } catch (NumberFormatException e) {
                anomalie(c, "Nombre invalide « " + v + " »");
                return null;
            }
        }

        Boolean ouiNon(int c) {
            String v = texte(c);
            if (v == null) return false;
            String n = normaliser(v);
            if (List.of("oui", "o", "true", "vrai", "1", "x").contains(n)) return true;
            if (List.of("non", "n", "false", "faux", "0").contains(n)) return false;
            anomalie(c, "Valeur attendue OUI ou NON, trouvée « " + v + " »");
            return false;
        }

        <E extends Enum<E>> E enumeration(int c, Class<E> type) {
            String v = texte(c);
            if (v == null) return null;
            String n = Normalizer.normalize(v, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                    .toUpperCase(Locale.ROOT).replaceAll("[^A-Z]+", "_").replaceAll("^_|_$", "");
            for (E e : type.getEnumConstants()) {
                if (e.name().equals(n)) return e;
            }
            anomalie(c, "Valeur « " + v + " » non reconnue (valeurs possibles : "
                    + String.join(", ", Arrays.stream(type.getEnumConstants()).map(Enum::name).toList()) + ")");
            return null;
        }
    }
}
