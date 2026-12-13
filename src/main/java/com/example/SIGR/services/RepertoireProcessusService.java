package com.example.SIGR.services;

import com.example.SIGR.dto.response.RepertoireProcessusLigne;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.EvaluationRepository;
import com.example.SIGR.repository.ProcessusRepository;
import com.example.SIGR.repository.RisqueRepository;
import com.example.SIGR.repository.UniteAdministrativeRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Répertoire des processus et répertoire synoptique des risques par
 * structure (observation INStaD n° 3).
 *
 * Classement des unités administratives à partir de leur hiérarchie :
 * - UA principale (SGM)            : UA racine (sans parent connu) ;
 * - UA parent (DG / dir. centrale) : enfant direct d'une UA principale ;
 * - directions opérationnelles     : l'UA parent elle-même et tous ses
 *   descendants (une hiérarchie plus profonde est aplatie à ce niveau).
 *
 * Les processus PILOTAGE d'une UA principale forment le « processus
 * principal », ceux d'une UA parent le « processus management ». Les
 * processus métier et support sont rattachés à leur direction ; les
 * processus de pilotage qui portent des risques y figurent aussi, afin
 * qu'aucun risque ne manque au répertoire synoptique.
 *
 * Le périmètre suit les filtres Hibernate actifs (ministère de l'agent ;
 * tous les ministères pour le SUPER_ADMIN).
 */
@Service
public class RepertoireProcessusService {

    private final UniteAdministrativeRepository uniteRepository;
    private final ProcessusRepository processusRepository;
    private final RisqueRepository risqueRepository;
    private final EvaluationRepository evaluationRepository;

    public RepertoireProcessusService(
            UniteAdministrativeRepository uniteRepository,
            ProcessusRepository processusRepository,
            RisqueRepository risqueRepository,
            EvaluationRepository evaluationRepository
    ) {
        this.uniteRepository = uniteRepository;
        this.processusRepository = processusRepository;
        this.risqueRepository = risqueRepository;
        this.evaluationRepository = evaluationRepository;
    }

    private static final Comparator<UniteAdministrative> PAR_CODE =
            Comparator.comparing(UniteAdministrative::getCode, Comparator.nullsLast(String::compareTo));

    // ================= CONSTRUCTION DES LIGNES =================

    @Transactional(readOnly = true)
    public List<RepertoireProcessusLigne> lignes(String codeMinistere) {

        List<UniteAdministrative> unites = uniteRepository.findAll().stream()
                .filter(u -> codeMinistere == null || codeMinistere.isBlank()
                        || (u.getMinistere() != null && codeMinistere.equals(u.getMinistere().getCode())))
                .collect(Collectors.toList());
        Set<String> idsUnites = unites.stream().map(UniteAdministrative::getId).collect(Collectors.toSet());

        Map<String, List<Processus>> processusParUnite = processusRepository.findAll().stream()
                .filter(p -> p.getUnite() != null && idsUnites.contains(p.getUnite().getId()))
                .sorted(Comparator.comparing(Processus::getCode))
                .collect(Collectors.groupingBy(p -> p.getUnite().getId(), LinkedHashMap::new, Collectors.toList()));

        Map<String, List<Risque>> risquesParProcessus = risqueRepository.findAll().stream()
                .filter(r -> r.getProcessus() != null && r.getStatut() != StatutRisque.SUPPRIME)
                .collect(Collectors.groupingBy(r -> r.getProcessus().getCode()));

        Map<String, Evaluation> derniereEvaluation = new HashMap<>();
        risquesParProcessus.values().forEach(liste -> liste.forEach(r ->
                evaluationRepository.findFirstByRisqueOrderByCreatedAtDesc(r)
                        .ifPresent(e -> derniereEvaluation.put(r.getCode(), e))));

        Map<String, List<UniteAdministrative>> enfants = unites.stream()
                .filter(u -> u.getParent() != null && idsUnites.contains(u.getParent().getId()))
                .collect(Collectors.groupingBy(u -> u.getParent().getId()));

        List<UniteAdministrative> racines = unites.stream()
                .filter(u -> u.getParent() == null || !idsUnites.contains(u.getParent().getId()))
                .sorted(Comparator
                        .comparing((UniteAdministrative u) -> u.getMinistere() != null ? u.getMinistere().getCode() : "")
                        .thenComparing(PAR_CODE))
                .collect(Collectors.toList());

        Contexte ctx = new Contexte(processusParUnite, risquesParProcessus, derniereEvaluation);
        List<RepertoireProcessusLigne> lignes = new ArrayList<>();

        for (UniteAdministrative racine : racines) {
            String principal = pilotage(ctx, racine);
            List<UniteAdministrative> parents = enfants.getOrDefault(racine.getId(), List.of())
                    .stream().sorted(PAR_CODE).toList();

            int avant = lignes.size();

            // Processus métier / support portés directement par l'UA principale
            ajouterDirection(lignes, ctx, racine, principal, null, null, racine);

            for (UniteAdministrative parent : parents) {
                String management = pilotage(ctx, parent);
                int avantParent = lignes.size();
                for (UniteAdministrative direction : descendance(parent, enfants)) {
                    ajouterDirection(lignes, ctx, racine, principal, parent, management, direction);
                }
                if (lignes.size() == avantParent) {
                    lignes.add(ligne(racine, principal, parent, management, null, null, null, null));
                }
            }

            if (lignes.size() == avant) {
                lignes.add(ligne(racine, principal, null, null, null, null, null, null));
            }
        }
        return lignes;
    }

    /** L'UA elle-même puis tous ses descendants, en profondeur, par code */
    private static List<UniteAdministrative> descendance(UniteAdministrative ua,
                                                         Map<String, List<UniteAdministrative>> enfants) {
        List<UniteAdministrative> resultat = new ArrayList<>();
        Deque<UniteAdministrative> pile = new ArrayDeque<>();
        pile.push(ua);
        Set<String> vus = new HashSet<>();
        while (!pile.isEmpty()) {
            UniteAdministrative u = pile.pop();
            if (!vus.add(u.getId())) continue; // garde-fou contre un cycle
            resultat.add(u);
            List<UniteAdministrative> fils = new ArrayList<>(enfants.getOrDefault(u.getId(), List.of()));
            fils.sort(PAR_CODE.reversed());
            fils.forEach(pile::push);
        }
        return resultat;
    }

    private record Contexte(
            Map<String, List<Processus>> processusParUnite,
            Map<String, List<Risque>> risquesParProcessus,
            Map<String, Evaluation> derniereEvaluation
    ) {}

    /** Libellés des processus de pilotage d'une UA, ou null */
    private static String pilotage(Contexte ctx, UniteAdministrative ua) {
        String texte = ctx.processusParUnite().getOrDefault(ua.getId(), List.of()).stream()
                .filter(p -> p.getTypeProcessus() == TypeProcessus.PILOTAGE)
                .map(Processus::getLibelle)
                .collect(Collectors.joining("\n"));
        return texte.isEmpty() ? null : texte;
    }

    /**
     * Lignes d'une direction : ses processus métier / support (avec ou sans
     * risque), et ses processus de pilotage qui portent des risques.
     */
    private void ajouterDirection(List<RepertoireProcessusLigne> lignes, Contexte ctx,
                                  UniteAdministrative racine, String principal,
                                  UniteAdministrative parent, String management,
                                  UniteAdministrative direction) {

        for (Processus p : ctx.processusParUnite().getOrDefault(direction.getId(), List.of())) {
            List<Risque> risques = ctx.risquesParProcessus().getOrDefault(p.getCode(), List.of());
            boolean pilotage = p.getTypeProcessus() == TypeProcessus.PILOTAGE;
            if (pilotage && risques.isEmpty()) continue;

            if (risques.isEmpty()) {
                lignes.add(ligne(racine, principal, parent, management, direction, p, null, null));
                continue;
            }
            risques.stream()
                    .sorted(Comparator
                            .comparing((Risque r) -> score(ctx.derniereEvaluation().get(r.getCode())),
                                    Comparator.reverseOrder())
                            .thenComparing(Risque::getCode))
                    .forEach(r -> lignes.add(ligne(racine, principal, parent, management, direction, p, r,
                            ctx.derniereEvaluation().get(r.getCode()))));
        }
    }

    private static int score(Evaluation e) {
        return e == null || e.getScoreResiduel() == null ? -1 : e.getScoreResiduel();
    }

    private static RepertoireProcessusLigne ligne(UniteAdministrative racine, String principal,
                                                  UniteAdministrative parent, String management,
                                                  UniteAdministrative direction, Processus p,
                                                  Risque r, Evaluation e) {
        Ministere m = racine.getMinistere();
        Agent pilote = p != null ? p.getProprietaire() : null;
        Integer rang = e != null ? e.getRangPriorite() : null;
        return new RepertoireProcessusLigne(
                m != null ? m.getCode() : null,
                m != null ? m.getNom() : null,
                racine.getCode(), racine.getLibelle(), principal,
                parent != null ? parent.getCode() : null,
                parent != null ? parent.getLibelle() : null,
                management,
                direction != null ? direction.getCode() : null,
                direction != null ? direction.getLibelle() : null,
                p != null ? p.getCode() : null,
                p != null ? p.getLibelle() : null,
                p != null ? p.getTypeProcessus() : null,
                pilote != null ? (pilote.getNom() + " " + Objects.toString(pilote.getPrenoms(), "")).trim() : null,
                r != null ? r.getCode() : null,
                r != null ? r.getLibelle() : null,
                e != null ? e.getScoreResiduel() : null,
                rang,
                r == null ? null : libelleCriticite(rang)
        );
    }

    /** Même échelle que la priorité des évaluations (1 faible, 2 moyen, 3 critique) */
    public static String libelleCriticite(Integer rang) {
        if (rang == null) return "Non évalué";
        return switch (rang) {
            case 3 -> "Critique";
            case 2 -> "Moyen";
            default -> "Faible";
        };
    }

    // ================= EXPORT EXCEL =================

    /** Mise en forme d'une colonne (le contenu reste celui de la maquette) */
    private enum Genre { UA_PRINCIPAL, PILOTAGE_PRINCIPAL, UA_PARENT, PILOTAGE_MANAGEMENT, DIRECTION, PROCESSUS, RISQUE, CRITICITE }

    private record Colonne(String titre, int largeur, Function<RepertoireProcessusLigne, String> valeur,
                           boolean fusionnable, Genre genre) {}

    /** Maquette : les UA sont désignées par leur sigle (code) */
    private static String uaTexte(String code) {
        return code;
    }

    /** Maquette : « Processus 1 (metier) », « Processus n (support) » */
    private static String processusTexte(RepertoireProcessusLigne l) {
        if (l.codeProcessus() == null) return null;
        String type = l.typeProcessus() == null ? "" : switch (l.typeProcessus()) {
            case METIER -> " (métier)";
            case SUPPORT -> " (support)";
            case PILOTAGE -> " (pilotage)";
        };
        return l.libelleProcessus() + type;
    }

    /** Colonnes de la maquette « Répertoire des Processus » */
    private static final List<Colonne> COLONNES_PROCESSUS = List.of(
            new Colonne("UA principal (SGM)", 18, l -> uaTexte(l.codeUaPrincipale()), true, Genre.UA_PRINCIPAL),
            new Colonne("Processus principal", 30, RepertoireProcessusLigne::processusPrincipal, true, Genre.PILOTAGE_PRINCIPAL),
            new Colonne("UA parent (direction générale ou centrale)", 22, l -> uaTexte(l.codeUaParent()), true, Genre.UA_PARENT),
            new Colonne("Processus management", 30, RepertoireProcessusLigne::processusManagement, true, Genre.PILOTAGE_MANAGEMENT),
            new Colonne("Directions opérationnelles", 22, l -> uaTexte(l.codeDirection()), true, Genre.DIRECTION),
            new Colonne("Processus métiers ou support", 36, RepertoireProcessusService::processusTexte, true, Genre.PROCESSUS)
    );

    /** Colonnes de la maquette « Répertoire synoptique des risques par structure » */
    private static final List<Colonne> COLONNES_RISQUES;
    static {
        List<Colonne> c = new ArrayList<>(COLONNES_PROCESSUS);
        c.add(new Colonne("Risques", 40, RepertoireProcessusLigne::libelleRisque, false, Genre.RISQUE));
        c.add(new Colonne("Criticité (risques résiduels)", 18, RepertoireProcessusLigne::criticite, false, Genre.CRITICITE));
        COLONNES_RISQUES = List.copyOf(c);
    }

    @Transactional(readOnly = true)
    public byte[] exporterExcel(String codeMinistere) throws IOException {
        List<RepertoireProcessusLigne> lignes = lignes(codeMinistere);

        // Répertoire des processus : une ligne par processus (sans le détail des risques)
        Map<String, RepertoireProcessusLigne> parProcessus = new LinkedHashMap<>();
        for (RepertoireProcessusLigne l : lignes) {
            if (l.typeProcessus() == TypeProcessus.PILOTAGE) continue;
            String cle = l.codeUaPrincipale() + "|" + l.codeUaParent() + "|" + l.codeDirection() + "|" + l.codeProcessus();
            parProcessus.putIfAbsent(cle, l);
        }

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(wb);
            ecrireFeuille(wb, styles, "Synoptique des risques", "Répertoire synoptique des risques par structure",
                    COLONNES_RISQUES, lignes.stream().filter(l -> l.codeRisque() != null).toList());
            ecrireFeuille(wb, styles, "Répertoire des Processus", "Répertoire des Processus",
                    COLONNES_PROCESSUS, new ArrayList<>(parProcessus.values()));
            wb.write(out);
            return out.toByteArray();
        }
    }

    /**
     * Charte du fichier : en-têtes vert foncé, bandeau de structure,
     * teinte par niveau hiérarchique (UA principal, UA parent, direction)
     * et criticité colorée (rouge / orange / vert).
     */
    private static final class Styles {
        private final Workbook wb;
        final CellStyle titre, sousTitre, entete, structure, corps, risque;
        final Map<Genre, CellStyle> parGenre = new EnumMap<>(Genre.class);
        final CellStyle critique, moyen, faible, nonEvalue;

        Styles(Workbook wb) {
            this.wb = wb;

            titre = wb.createCellStyle();
            titre.setFont(police(16, true, "1F5135"));
            titre.setAlignment(HorizontalAlignment.LEFT);

            sousTitre = wb.createCellStyle();
            sousTitre.setFont(police(10, false, "64748B"));

            entete = cadre(fond("0F3D2E"));
            entete.setFont(police(10, true, "FFFFFF"));
            entete.setWrapText(true);
            entete.setAlignment(HorizontalAlignment.CENTER);
            entete.setVerticalAlignment(VerticalAlignment.CENTER);

            structure = cadre(fond("047857"));
            structure.setFont(police(12, true, "FFFFFF"));
            structure.setAlignment(HorizontalAlignment.CENTER);
            structure.setVerticalAlignment(VerticalAlignment.CENTER);

            corps = cadre(fond("FFFFFF"));
            corps.setFont(police(10, false, "1E293B"));
            corps.setWrapText(true);
            corps.setVerticalAlignment(VerticalAlignment.TOP);

            risque = corps;

            parGenre.put(Genre.UA_PRINCIPAL, sigle("E2E8F0", "0F172A"));
            parGenre.put(Genre.PILOTAGE_PRINCIPAL, texte("F1F5F9"));
            parGenre.put(Genre.UA_PARENT, sigle("D1FAE5", "065F46"));
            parGenre.put(Genre.PILOTAGE_MANAGEMENT, texte("ECFDF5"));
            parGenre.put(Genre.DIRECTION, sigle("E0F2FE", "075985"));
            parGenre.put(Genre.PROCESSUS, texte("FFFFFF"));
            parGenre.put(Genre.RISQUE, corps);

            critique = criticite("FEE2E2", "B91C1C");
            moyen = criticite("FEF3C7", "B45309");
            faible = criticite("D1FAE5", "047857");
            nonEvalue = criticite("F1F5F9", "64748B");
        }

        private Font police(int taille, boolean gras, String rgb) {
            org.apache.poi.xssf.usermodel.XSSFFont f = (org.apache.poi.xssf.usermodel.XSSFFont) wb.createFont();
            f.setFontName("Calibri");
            f.setFontHeightInPoints((short) taille);
            f.setBold(gras);
            f.setColor(couleur(rgb));
            return f;
        }

        private static org.apache.poi.xssf.usermodel.XSSFColor couleur(String rgb) {
            byte[] b = java.util.HexFormat.of().parseHex(rgb);
            return new org.apache.poi.xssf.usermodel.XSSFColor(b, null);
        }

        private CellStyle fond(String rgb) {
            org.apache.poi.xssf.usermodel.XSSFCellStyle st = (org.apache.poi.xssf.usermodel.XSSFCellStyle) wb.createCellStyle();
            st.setFillForegroundColor(couleur(rgb));
            st.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            return st;
        }

        private static CellStyle cadre(CellStyle st) {
            org.apache.poi.xssf.usermodel.XSSFCellStyle x = (org.apache.poi.xssf.usermodel.XSSFCellStyle) st;
            x.setBorderTop(BorderStyle.THIN);
            x.setBorderBottom(BorderStyle.THIN);
            x.setBorderLeft(BorderStyle.THIN);
            x.setBorderRight(BorderStyle.THIN);
            org.apache.poi.xssf.usermodel.XSSFColor gris = couleur("CBD5E1");
            x.setTopBorderColor(gris);
            x.setBottomBorderColor(gris);
            x.setLeftBorderColor(gris);
            x.setRightBorderColor(gris);
            return x;
        }

        /** Sigle d'UA : gras, centré, sur la teinte de son niveau */
        private CellStyle sigle(String fondRgb, String texteRgb) {
            CellStyle st = cadre(fond(fondRgb));
            st.setFont(police(10, true, texteRgb));
            st.setAlignment(HorizontalAlignment.CENTER);
            st.setVerticalAlignment(VerticalAlignment.CENTER);
            st.setWrapText(true);
            return st;
        }

        private CellStyle texte(String fondRgb) {
            CellStyle st = cadre(fond(fondRgb));
            st.setFont(police(10, false, "1E293B"));
            st.setWrapText(true);
            st.setVerticalAlignment(VerticalAlignment.CENTER);
            return st;
        }

        private CellStyle criticite(String fondRgb, String texteRgb) {
            CellStyle st = cadre(fond(fondRgb));
            st.setFont(police(10, true, texteRgb));
            st.setAlignment(HorizontalAlignment.CENTER);
            st.setVerticalAlignment(VerticalAlignment.CENTER);
            return st;
        }

        CellStyle pour(Colonne c, RepertoireProcessusLigne l) {
            if (c.genre() != Genre.CRITICITE) return parGenre.getOrDefault(c.genre(), corps);
            if (l.rangPriorite() == null) return nonEvalue;
            return switch (l.rangPriorite()) {
                case 3 -> critique;
                case 2 -> moyen;
                default -> faible;
            };
        }
    }

    private void ecrireFeuille(Workbook wb, Styles styles, String nomFeuille, String titre,
                               List<Colonne> colonnes, List<RepertoireProcessusLigne> lignes) {
        Sheet sheet = wb.createSheet(nomFeuille);
        int nbCol = colonnes.size();
        for (int c = 0; c < nbCol; c++) {
            sheet.setColumnWidth(c, colonnes.get(c).largeur() * 256);
        }

        int r = 0;
        Row rt = sheet.createRow(r);
        rt.setHeightInPoints(26);
        Cell t = rt.createCell(0);
        t.setCellValue(titre);
        t.setCellStyle(styles.titre);
        sheet.addMergedRegion(new CellRangeAddress(r, r, 0, nbCol - 1));
        r++;
        Cell st = sheet.createRow(r).createCell(0);
        st.setCellValue("Généré le " + java.time.LocalDate.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " — SIGR");
        st.setCellStyle(styles.sousTitre);
        sheet.addMergedRegion(new CellRangeAddress(r, r, 0, nbCol - 1));
        r += 2;

        if (lignes.isEmpty()) {
            sheet.createRow(r).createCell(0).setCellValue("Aucune donnée.");
            return;
        }

        // Un bloc par structure (ministère), comme dans la maquette
        Map<String, List<RepertoireProcessusLigne>> parMinistere = lignes.stream()
                .collect(Collectors.groupingBy(l -> Objects.toString(l.nomMinistere(), "Structure non renseignée"),
                        LinkedHashMap::new, Collectors.toList()));

        for (Map.Entry<String, List<RepertoireProcessusLigne>> bloc : parMinistere.entrySet()) {
            Row rs = sheet.createRow(r);
            rs.setHeightInPoints(24);
            for (int c = 0; c < nbCol; c++) rs.createCell(c).setCellStyle(styles.structure);
            rs.getCell(0).setCellValue("Structure : " + bloc.getKey());
            sheet.addMergedRegion(new CellRangeAddress(r, r, 0, nbCol - 1));
            r++;

            Row re = sheet.createRow(r++);
            re.setHeightInPoints(32);
            for (int c = 0; c < nbCol; c++) {
                Cell cell = re.createCell(c);
                cell.setCellValue(colonnes.get(c).titre());
                cell.setCellStyle(styles.entete);
            }

            int debut = r;
            List<RepertoireProcessusLigne> donnees = bloc.getValue();
            String[][] valeurs = new String[donnees.size()][nbCol];
            for (int i = 0; i < donnees.size(); i++) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < nbCol; c++) {
                    String v = colonnes.get(c).valeur().apply(donnees.get(i));
                    valeurs[i][c] = v;
                    Cell cell = row.createCell(c);
                    cell.setCellValue(v == null ? "" : v);
                    cell.setCellStyle(styles.pour(colonnes.get(c), donnees.get(i)));
                }
            }
            fusionnerVerticalement(sheet, colonnes, valeurs, debut);
            r++;
        }

        sheet.setDisplayGridlines(false);
        sheet.getPrintSetup().setLandscape(true);
        sheet.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
        sheet.setFitToPage(true);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
    }

    /**
     * Fusionne, colonne par colonne, les cellules consécutives d'un même
     * regroupement : une cellule ne fusionne avec la précédente que si toutes
     * les colonnes fusionnables à sa gauche sont identiques (même branche).
     */
    private static void fusionnerVerticalement(Sheet sheet, List<Colonne> colonnes, String[][] v, int ligneDebut) {
        int n = v.length;
        for (int c = 0; c < colonnes.size(); c++) {
            if (!colonnes.get(c).fusionnable()) continue;
            int i = 0;
            while (i < n) {
                int j = i + 1;
                while (j < n && memeBranche(colonnes, v[i], v[j], c)) j++;
                if (j - i > 1) {
                    sheet.addMergedRegion(new CellRangeAddress(ligneDebut + i, ligneDebut + j - 1, c, c));
                }
                i = j;
            }
        }
    }

    private static boolean memeBranche(List<Colonne> colonnes, String[] a, String[] b, int jusqua) {
        for (int c = 0; c <= jusqua; c++) {
            if (!colonnes.get(c).fusionnable()) continue;
            if (!Objects.equals(a[c], b[c])) return false;
        }
        return true;
    }
}
