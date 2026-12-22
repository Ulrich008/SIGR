package com.example.SIGR.services;

import com.example.SIGR.entity.*;
import com.example.SIGR.repository.ActionRepository;
import com.example.SIGR.repository.IndicateurPerformanceRepository;
import com.example.SIGR.repository.PlanMitigationRepository;
import com.example.SIGR.repository.RisqueRepository;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPCellEvent;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Export d'un plan de mitigation (généré à partir des actions et indicateurs
 * sélectionnés) en PDF et en Excel : bandeau de titre, indicateurs clés,
 * risques couverts, actions de maîtrise et indicateurs de suivi.
 */
@Service
public class PlanMitigationExportService {

    // ================= PALETTE =================
    private static final Color NAVY = new Color(0x0F, 0x17, 0x2A);
    private static final Color SLATE_800 = new Color(0x1E, 0x29, 0x3B);
    private static final Color SLATE_500 = new Color(0x64, 0x74, 0x8B);
    private static final Color SLATE_300 = new Color(0xCB, 0xD5, 0xE1);
    private static final Color SLATE_200 = new Color(0xE2, 0xE8, 0xF0);
    private static final Color SLATE_50 = new Color(0xF8, 0xFA, 0xFC);
    private static final Color EMERALD = new Color(0x05, 0x96, 0x69);
    private static final Color EMERALD_CLAIR = new Color(0xD1, 0xFA, 0xE5);
    private static final Color BLEU = new Color(0x1D, 0x4E, 0xD8);
    private static final Color BLEU_CLAIR = new Color(0xDB, 0xEA, 0xFE);
    private static final Color AMBRE = new Color(0xB4, 0x53, 0x09);
    private static final Color AMBRE_CLAIR = new Color(0xFE, 0xF3, 0xC7);
    private static final Color ROUGE = new Color(0xB9, 0x1C, 0x1C);
    private static final Color ROUGE_CLAIR = new Color(0xFE, 0xE2, 0xE2);
    private static final Color GRIS_CLAIR = new Color(0xF1, 0xF5, 0xF9);

    private static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm");

    private final PlanMitigationRepository planRepository;
    private final ActionRepository actionRepository;
    private final IndicateurPerformanceRepository indicateurRepository;
    private final RisqueRepository risqueRepository;

    public PlanMitigationExportService(PlanMitigationRepository planRepository,
                                       ActionRepository actionRepository,
                                       IndicateurPerformanceRepository indicateurRepository,
                                       RisqueRepository risqueRepository) {
        this.planRepository = planRepository;
        this.actionRepository = actionRepository;
        this.indicateurRepository = indicateurRepository;
        this.risqueRepository = risqueRepository;
    }

    // =========================================================
    // MODÈLE COMMUN AUX DEUX FORMATS
    // =========================================================

    private record Statut(String libelle, Color texte, Color fond) {
    }

    private record LigneRisque(String code, String libelle, String processus, String unite) {
    }

    private record LigneAction(String code, String libelle, String risque, String responsable, String periode,
                               BigDecimal cout, Integer poids, Statut statut, boolean ptar, String mode) {
    }

    private record LigneIndicateur(String code, String libelle, String action, String unite, String frequence,
                                   String cible, String obtenue, String echeance, Statut statut) {
    }

    private record Donnees(String code, String libelle, String description, String unites, String ministere,
                           String dateCreation, Statut statutPlan, Statut validation, String genereLe,
                           List<LigneRisque> risques, List<LigneAction> actions, List<LigneIndicateur> indicateurs,
                           BigDecimal coutTotal, int avancement) {
    }

    private Donnees charger(String code) {
        PlanMitigation plan = planRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Plan de mitigation introuvable : " + code));

        List<Action> actions = new ArrayList<>(actionRepository.findByPlanMitigation(plan));
        actions.sort(Comparator.comparing(Action::getCode, Comparator.nullsLast(Comparator.naturalOrder())));

        // Indicateurs rattachés au plan, ou à l'une de ses actions
        Map<String, IndicateurPerformance> indicateurs = new LinkedHashMap<>();
        indicateurRepository.findByPlanMitigation(plan).forEach(i -> indicateurs.put(i.getCode(), i));
        if (!actions.isEmpty()) {
            indicateurRepository.findByAction_CodeIn(actions.stream().map(Action::getCode).toList())
                    .forEach(i -> indicateurs.putIfAbsent(i.getCode(), i));
        }

        // Risques : ceux du plan, puis ceux des actions et indicateurs
        Map<String, Risque> risques = new LinkedHashMap<>();
        if (plan.getRisques() != null) plan.getRisques().forEach(r -> risques.put(r.getCode(), r));
        actions.stream().map(Action::getCodeRisque).filter(Objects::nonNull).distinct()
                .filter(c -> !risques.containsKey(c))
                .forEach(c -> risqueRepository.findByCode(c).ifPresent(r -> risques.put(c, r)));
        indicateurs.values().stream().map(IndicateurPerformance::getRisque).filter(Objects::nonNull)
                .forEach(r -> risques.putIfAbsent(r.getCode(), r));

        Set<String> unites = new LinkedHashSet<>();
        String ministere = null;
        List<LigneRisque> lignesRisques = new ArrayList<>();
        for (Risque r : risques.values()) {
            Processus p = r.getProcessus();
            UniteAdministrative ua = p != null ? p.getUnite() : null;
            if (ua != null) {
                unites.add(ua.getLibelle() != null ? ua.getLibelle() : ua.getCode());
                if (ministere == null && ua.getMinistere() != null) ministere = ua.getMinistere().getNom();
            }
            lignesRisques.add(new LigneRisque(r.getCode(), r.getLibelle(),
                    p != null ? p.getLibelle() : "", ua != null ? ua.getCode() : ""));
        }

        List<LigneAction> lignesActions = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        int terminees = 0, comptees = 0;
        for (Action a : actions) {
            Risque r = a.getCodeRisque() != null ? risques.get(a.getCodeRisque()) : null;
            Agent resp = a.getResponsable();
            String libelle = a.getLibelles() != null && !a.getLibelles().isEmpty()
                    ? a.getLibelles().stream().filter(Objects::nonNull).map(String::trim)
                    .filter(s -> !s.isEmpty()).collect(Collectors.joining("\n"))
                    : texte(a.getLibelle());
            lignesActions.add(new LigneAction(a.getCode(), libelle,
                    r != null ? r.getCode() + " · " + texte(r.getLibelle()) : texte(a.getCodeRisque()),
                    resp != null ? (texte(resp.getNom()) + " " + texte(resp.getPrenoms())).trim() : "",
                    periode(a.getDateDebut(), a.getDateFin()),
                    a.getCoutEstimatif(), a.getPoids(), statutAction(a.getStatut()),
                    Boolean.TRUE.equals(a.getInscritPta()),
                    a.getModeExecution() != null ? a.getModeExecution().getLibelle() : ""));
            if (a.getCoutEstimatif() != null) total = total.add(a.getCoutEstimatif());
            if (a.getStatut() != StatutAction.ANNULEE) {
                comptees++;
                if (a.getStatut() == StatutAction.TERMINEE) terminees++;
            }
        }

        List<LigneIndicateur> lignesIndicateurs = indicateurs.values().stream()
                .sorted(Comparator.comparing(IndicateurPerformance::getCode, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(i -> new LigneIndicateur(i.getCode(), texte(i.getLibelle()),
                        i.getAction() != null ? i.getAction().getCode() : "",
                        i.getUniteMesure() != null ? texte(i.getUniteMesure().getLibelle()) : "",
                        frequence(i.getFrequence()), texte(i.getValeurCible()), texte(i.getValeurObtenue()),
                        i.getDateFin() != null ? i.getDateFin().format(FR) : "",
                        statutIndicateur(i.getStatut())))
                .toList();

        return new Donnees(plan.getCode(), texte(plan.getLibelle()), texte(plan.getDescription()),
                String.join(", ", unites), ministere != null ? ministere : "",
                plan.getDateCreation() != null ? plan.getDateCreation().format(FR) : "",
                statutPlan(plan.getStatut()), etapeValidation(plan.getValidation()),
                LocalDateTime.now().format(FR_HEURE),
                lignesRisques, lignesActions, lignesIndicateurs, total,
                comptees == 0 ? 0 : Math.round(terminees * 100f / comptees));
    }

    // =========================================================
    // PDF
    // =========================================================

    @Transactional(readOnly = true)
    public byte[] pdf(String code) {
        Donnees d = charger(code);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 32, 32, 30, 42);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            Polices f = new Polices();
            writer.setPageEvent(new PiedDePage(f, "SIGR  ·  Plan de mitigation " + d.code()));
            doc.addTitle("Plan de mitigation " + d.code());
            doc.addCreator("SIGR");
            doc.open();

            doc.add(bandeau(d, f));
            doc.add(espace(10));
            doc.add(cartes(d, f));
            doc.add(espace(12));
            doc.add(informations(d, f));

            titreSection(doc, f, "Risques couverts", d.risques().size());
            if (d.risques().isEmpty()) doc.add(vide(f, "Aucun risque rattaché à ce plan."));
            else doc.add(tableRisques(d, f));

            titreSection(doc, f, "Actions de maîtrise", d.actions().size());
            if (d.actions().isEmpty()) doc.add(vide(f, "Aucune action rattachée à ce plan."));
            else doc.add(tableActions(d, f));

            titreSection(doc, f, "Indicateurs de suivi", d.indicateurs().size());
            if (d.indicateurs().isEmpty()) doc.add(vide(f, "Aucun indicateur rattaché à ce plan."));
            else doc.add(tableIndicateurs(d, f));

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Génération du PDF du plan de mitigation impossible : " + e.getMessage(), e);
        }
    }

    /** Polices Helvetica (encodage CP1252 : accents français, « », –, •) */
    private static final class Polices {
        final BaseFont normal;
        final BaseFont gras;

        Polices() throws Exception {
            normal = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, false);
            gras = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, false);
        }

        Font n(float taille, Color c) { return new Font(normal, taille, Font.NORMAL, c); }

        Font b(float taille, Color c) { return new Font(gras, taille, Font.NORMAL, c); }
    }

    /** Fond arrondi (cartes, pastilles) dessiné derrière la cellule */
    private record Arrondi(Color fond, Color bord, float rayon, float marge) implements PdfPCellEvent {
        @Override
        public void cellLayout(PdfPCell cell, Rectangle r, PdfContentByte[] canvases) {
            PdfContentByte cb = canvases[PdfPTable.BACKGROUNDCANVAS];
            cb.saveState();
            cb.setColorFill(fond);
            cb.roundRectangle(r.getLeft() + marge, r.getBottom() + marge,
                    r.getWidth() - 2 * marge, r.getHeight() - 2 * marge, rayon);
            if (bord != null) {
                cb.setColorStroke(bord);
                cb.setLineWidth(0.7f);
                cb.fillStroke();
            } else {
                cb.fill();
            }
            cb.restoreState();
        }
    }

    /** Pastille de statut : fond arrondi ajusté à la largeur du texte */
    private record Pastille(Statut statut, BaseFont police, float taille) implements PdfPCellEvent {
        @Override
        public void cellLayout(PdfPCell cell, Rectangle r, PdfContentByte[] canvases) {
            float largeur = police.getWidthPoint(statut.libelle(), taille) + 12;
            float hauteur = taille + 7;
            float x = r.getLeft() + 5;
            float y = r.getTop() - 5 - hauteur;
            PdfContentByte cb = canvases[PdfPTable.BACKGROUNDCANVAS];
            cb.saveState();
            cb.setColorFill(statut.fond());
            cb.roundRectangle(x, y, Math.min(largeur, r.getWidth() - 8), hauteur, hauteur / 2);
            cb.fill();
            cb.restoreState();
        }
    }

    /** Pied de page : filet, référence du document et pagination */
    private static final class PiedDePage extends PdfPageEventHelper {
        private final Polices f;
        private final String reference;

        PiedDePage(Polices f, String reference) {
            this.f = f;
            this.reference = reference;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float y = document.bottom() - 16;
            cb.saveState();
            cb.setColorStroke(SLATE_200);
            cb.setLineWidth(0.6f);
            cb.moveTo(document.left(), y + 10);
            cb.lineTo(document.right(), y + 10);
            cb.stroke();
            cb.restoreState();
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase(reference, f.n(7.5f, SLATE_500)), document.left(), y, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Page " + writer.getPageNumber(), f.b(7.5f, SLATE_500)), document.right(), y, 0);
        }
    }

    private PdfPTable bandeau(Donnees d, Polices f) {
        PdfPTable t = new PdfPTable(new float[]{3.2f, 1.3f});
        t.setWidthPercentage(100);

        PdfPCell gauche = new PdfPCell();
        gauche.setBorder(Rectangle.NO_BORDER);
        gauche.setBackgroundColor(NAVY);
        gauche.setPadding(18);
        gauche.setPaddingBottom(20);
        Paragraph sur = new Paragraph("PLAN DE MITIGATION DES RISQUES", f.b(8.5f, new Color(0x34, 0xD3, 0x99)));
        sur.setSpacingAfter(6);
        gauche.addElement(sur);
        Paragraph titre = new Paragraph(d.libelle().isEmpty() ? d.code() : d.libelle(), f.b(19, Color.WHITE));
        titre.setLeading(23);
        titre.setSpacingAfter(8);
        gauche.addElement(titre);
        String contexte = joindre(" · ", d.code(), d.unites(), d.ministere());
        gauche.addElement(new Paragraph(contexte, f.n(9, SLATE_300)));
        t.addCell(gauche);

        PdfPCell droite = new PdfPCell();
        droite.setBorder(Rectangle.NO_BORDER);
        droite.setBackgroundColor(SLATE_800);
        droite.setPadding(18);
        droite.setVerticalAlignment(Element.ALIGN_MIDDLE);
        droite.addElement(metaPdf(f, "Statut", d.statutPlan().libelle()));
        droite.addElement(metaPdf(f, "Validation", d.validation().libelle()));
        droite.addElement(metaPdf(f, "Créé le", d.dateCreation().isEmpty() ? "—" : d.dateCreation()));
        droite.addElement(metaPdf(f, "Édité le", d.genereLe()));
        t.addCell(droite);

        // Filet d'accent sous le bandeau
        PdfPCell filet = new PdfPCell();
        filet.setColspan(2);
        filet.setFixedHeight(3);
        filet.setBorder(Rectangle.NO_BORDER);
        filet.setBackgroundColor(EMERALD);
        t.addCell(filet);
        return t;
    }

    private Paragraph metaPdf(Polices f, String libelle, String valeur) {
        Paragraph p = new Paragraph();
        p.add(new Chunk(libelle.toUpperCase(Locale.FRENCH) + "   ", f.b(6.5f, SLATE_300)));
        p.add(new Chunk(valeur, f.b(9, Color.WHITE)));
        p.setSpacingAfter(4);
        return p;
    }

    private PdfPTable cartes(Donnees d, Polices f) {
        PdfPTable t = new PdfPTable(5);
        t.setWidthPercentage(100);
        carte(t, f, "Risques couverts", String.valueOf(d.risques().size()), "rattachés au plan", BLEU);
        carte(t, f, "Actions", String.valueOf(d.actions().size()),
                d.actions().stream().filter(LigneAction::ptar).count() + " inscrite(s) au PTAR", EMERALD);
        carte(t, f, "Indicateurs", String.valueOf(d.indicateurs().size()), "de suivi", new Color(0x7C, 0x3A, 0xED));
        carte(t, f, "Coût estimatif", montant(d.coutTotal()), "FCFA", AMBRE);
        carte(t, f, "Avancement", d.avancement() + " %", "actions terminées", d.avancement() >= 100 ? EMERALD : SLATE_800);
        return t;
    }

    private void carte(PdfPTable t, Polices f, String libelle, String valeur, String note, Color accent) {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setCellEvent(new Arrondi(SLATE_50, SLATE_200, 6, 3));
        c.setPadding(13);
        c.setPaddingLeft(15);
        Paragraph l = new Paragraph(libelle.toUpperCase(Locale.FRENCH), f.b(7, SLATE_500));
        l.setSpacingAfter(4);
        c.addElement(l);
        Paragraph v = new Paragraph(valeur, f.b(18, accent));
        v.setLeading(21);
        c.addElement(v);
        c.addElement(new Paragraph(note, f.n(7.5f, SLATE_500)));
        t.addCell(c);
    }

    private PdfPTable informations(Donnees d, Polices f) {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setCellEvent(new Arrondi(Color.WHITE, SLATE_200, 6, 0));
        c.setPadding(13);
        Paragraph l = new Paragraph("DESCRIPTION", f.b(7, SLATE_500));
        l.setSpacingAfter(4);
        c.addElement(l);
        c.addElement(new Paragraph(d.description().isEmpty() ? "Aucune description." : d.description(),
                f.n(9, d.description().isEmpty() ? SLATE_500 : SLATE_800)));
        t.addCell(c);
        return t;
    }

    /** Titre de section : barre d'accent, titre et compteur en pastille */
    private void titreSection(Document doc, Polices f, String titre, int nombre) throws Exception {
        doc.add(espace(14));
        PdfPTable t = new PdfPTable(new float[]{0.06f, 2.6f, 0.32f, 10f});
        t.setWidthPercentage(100);
        t.setSpacingAfter(8);
        PdfPCell barre = new PdfPCell();
        barre.setBorder(Rectangle.NO_BORDER);
        barre.setCellEvent(new Arrondi(EMERALD, null, 1.5f, 1));
        barre.setFixedHeight(18);
        t.addCell(barre);
        PdfPCell texte = new PdfPCell(new Phrase(titre, f.b(12.5f, NAVY)));
        texte.setBorder(Rectangle.NO_BORDER);
        texte.setVerticalAlignment(Element.ALIGN_MIDDLE);
        texte.setPaddingLeft(8);
        texte.setPaddingBottom(4);
        t.addCell(texte);
        PdfPCell compteur = new PdfPCell(new Phrase(String.valueOf(nombre), f.b(8, SLATE_800)));
        compteur.setBorder(Rectangle.NO_BORDER);
        compteur.setHorizontalAlignment(Element.ALIGN_CENTER);
        compteur.setVerticalAlignment(Element.ALIGN_MIDDLE);
        compteur.setPaddingBottom(4);
        compteur.setCellEvent(new Arrondi(GRIS_CLAIR, null, 7, 1.5f));
        t.addCell(compteur);
        PdfPCell reste = new PdfPCell();
        reste.setBorder(Rectangle.NO_BORDER);
        t.addCell(reste);
        t.setKeepTogether(true);
        doc.add(t);
    }

    private PdfPTable tableRisques(Donnees d, Polices f) {
        PdfPTable t = table(new float[]{1.35f, 4.6f, 3.2f, 1.2f});
        entetes(t, f, "Code", "Risque", "Processus", "UA");
        int i = 0;
        for (LigneRisque r : d.risques()) {
            Color fond = i++ % 2 == 0 ? Color.WHITE : SLATE_50;
            t.addCell(cellule(r.code(), f.b(8, NAVY), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(r.libelle(), f.n(8, SLATE_800), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(r.processus(), f.n(8, SLATE_500), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(r.unite(), f.b(8, SLATE_500), fond, Element.ALIGN_LEFT));
        }
        return t;
    }

    private PdfPTable tableActions(Donnees d, Polices f) {
        PdfPTable t = table(new float[]{1.35f, 3.6f, 2.3f, 1.7f, 1.6f, 1.3f, 0.7f, 1.3f, 0.7f});
        entetes(t, f, "Code", "Action de maîtrise", "Risque", "Responsable", "Période", "Coût (FCFA)", "Poids", "Statut", "PTAR");
        int i = 0;
        for (LigneAction a : d.actions()) {
            Color fond = i++ % 2 == 0 ? Color.WHITE : SLATE_50;
            t.addCell(cellule(a.code(), f.b(8, NAVY), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(a.libelle(), f.n(8, SLATE_800), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(a.risque(), f.n(7.5f, SLATE_500), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(a.responsable().isEmpty() ? "—" : a.responsable(), f.n(8, SLATE_800), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(a.periode(), f.n(7.5f, SLATE_800), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(a.cout() != null ? montant(a.cout()) : "—", f.b(8, SLATE_800), fond, Element.ALIGN_RIGHT));
            t.addCell(cellule(a.poids() != null ? a.poids() + " %" : "—", f.n(8, SLATE_800), fond, Element.ALIGN_CENTER));
            t.addCell(pastille(a.statut(), f, fond));
            t.addCell(cellule(a.ptar() ? "Oui" : "Non", f.b(8, a.ptar() ? EMERALD : SLATE_500), fond, Element.ALIGN_CENTER));
        }
        // Ligne de total
        PdfPCell libelle = cellule("Coût estimatif total", f.b(8.5f, Color.WHITE), SLATE_800, Element.ALIGN_RIGHT);
        libelle.setColspan(5);
        t.addCell(libelle);
        t.addCell(cellule(montant(d.coutTotal()), f.b(8.5f, Color.WHITE), SLATE_800, Element.ALIGN_RIGHT));
        PdfPCell reste = cellule("", f.n(8, Color.WHITE), SLATE_800, Element.ALIGN_LEFT);
        reste.setColspan(3);
        t.addCell(reste);
        return t;
    }

    private PdfPTable tableIndicateurs(Donnees d, Polices f) {
        PdfPTable t = table(new float[]{1.1f, 3.6f, 1.35f, 1.4f, 1.2f, 1.1f, 1.1f, 1.1f, 1.9f});
        entetes(t, f, "Code", "Indicateur", "Action", "Unité", "Fréquence", "Cible", "Obtenue", "Échéance", "Statut");
        int i = 0;
        for (LigneIndicateur x : d.indicateurs()) {
            Color fond = i++ % 2 == 0 ? Color.WHITE : SLATE_50;
            t.addCell(cellule(x.code(), f.b(8, NAVY), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(x.libelle(), f.n(8, SLATE_800), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(x.action().isEmpty() ? "—" : x.action(), f.n(8, SLATE_500), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(x.unite(), f.n(8, SLATE_800), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(x.frequence(), f.n(8, SLATE_800), fond, Element.ALIGN_LEFT));
            t.addCell(cellule(x.cible().isEmpty() ? "—" : x.cible(), f.b(8, SLATE_800), fond, Element.ALIGN_CENTER));
            t.addCell(cellule(x.obtenue().isEmpty() ? "—" : x.obtenue(), f.b(8, SLATE_800), fond, Element.ALIGN_CENTER));
            t.addCell(cellule(x.echeance().isEmpty() ? "—" : x.echeance(), f.n(8, SLATE_800), fond, Element.ALIGN_CENTER));
            t.addCell(pastille(x.statut(), f, fond));
        }
        return t;
    }

    private static PdfPTable table(float[] largeurs) {
        PdfPTable t = new PdfPTable(largeurs);
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        t.setSplitLate(true);
        t.setSplitRows(true);
        return t;
    }

    private static void entetes(PdfPTable t, Polices f, String... titres) {
        for (String titre : titres) {
            PdfPCell c = new PdfPCell(new Phrase(titre.toUpperCase(Locale.FRENCH), f.b(7, Color.WHITE)));
            c.setBackgroundColor(NAVY);
            c.setBorder(Rectangle.NO_BORDER);
            c.setPaddingTop(7);
            c.setPaddingBottom(8);
            c.setPaddingLeft(6);
            c.setPaddingRight(6);
            t.addCell(c);
        }
    }

    private static PdfPCell cellule(String texte, Font police, Color fond, int alignement) {
        PdfPCell c = new PdfPCell(new Phrase(texte == null ? "" : texte, police));
        c.setBackgroundColor(fond);
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(SLATE_200);
        c.setBorderWidth(0.6f);
        c.setHorizontalAlignment(alignement);
        c.setVerticalAlignment(Element.ALIGN_TOP);
        c.setPadding(6);
        c.setPaddingBottom(7);
        c.setLeading(0, 1.25f);
        return c;
    }

    private static PdfPCell pastille(Statut s, Polices f, Color fond) {
        PdfPCell c = cellule(s.libelle(), f.b(7, s.texte()), fond, Element.ALIGN_LEFT);
        c.setPaddingLeft(11);
        c.setPaddingTop(7.5f);
        c.setCellEvent(new Pastille(s, f.gras, 7));
        return c;
    }

    private static Paragraph vide(Polices f, String texte) {
        Paragraph p = new Paragraph(texte, f.n(9, SLATE_500));
        p.setIndentationLeft(4);
        return p;
    }

    private static Paragraph espace(float hauteur) {
        Paragraph p = new Paragraph(" ");
        p.setLeading(hauteur);
        return p;
    }

    // =========================================================
    // EXCEL
    // =========================================================

    @Transactional(readOnly = true)
    public byte[] excel(String code) {
        Donnees d = charger(code);
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles s = new Styles(wb);
            feuilleSynthese(wb, s, d);
            feuilleRisques(wb, s, d);
            feuilleActions(wb, s, d);
            feuilleIndicateurs(wb, s, d);
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Génération de l'Excel du plan de mitigation impossible : " + e.getMessage(), e);
        }
    }

    /** Styles partagés du classeur */
    private static final class Styles {
        final XSSFWorkbook wb;
        final XSSFCellStyle bandeau, sousBandeau, accent, carteLibelle, carteNote, infoCle, infoValeur,
                titre, sousTitre, entete, texte, texteZebre, code, codeZebre, montant, montantZebre,
                centre, centreZebre, totalLibelle, totalMontant;
        private final Map<String, XSSFCellStyle> cache = new HashMap<>();

        Styles(XSSFWorkbook wb) {
            this.wb = wb;
            bandeau = style(NAVY, police(true, 18, Color.WHITE), HorizontalAlignment.LEFT, false);
            bandeau.setIndention((short) 1);
            sousBandeau = style(NAVY, police(false, 10, SLATE_300), HorizontalAlignment.LEFT, false);
            sousBandeau.setIndention((short) 1);
            accent = style(EMERALD, police(false, 2, EMERALD), HorizontalAlignment.LEFT, false);
            carteLibelle = style(SLATE_50, police(true, 8, SLATE_500), HorizontalAlignment.LEFT, false);
            carteLibelle.setIndention((short) 1);
            cadre(carteLibelle, true, false);
            carteNote = style(SLATE_50, police(false, 8, SLATE_500), HorizontalAlignment.LEFT, false);
            carteNote.setIndention((short) 1);
            cadre(carteNote, false, true);
            infoCle = style(SLATE_50, police(true, 9, SLATE_500), HorizontalAlignment.LEFT, true);
            infoCle.setIndention((short) 1);
            bordureBas(infoCle);
            infoValeur = style(Color.WHITE, police(false, 10, SLATE_800), HorizontalAlignment.LEFT, true);
            infoValeur.setIndention((short) 1);
            bordureBas(infoValeur);
            titre = style(Color.WHITE, police(true, 14, NAVY), HorizontalAlignment.LEFT, false);
            sousTitre = style(Color.WHITE, police(false, 9, SLATE_500), HorizontalAlignment.LEFT, false);
            entete = style(NAVY, police(true, 9, Color.WHITE), HorizontalAlignment.LEFT, true);
            entete.setVerticalAlignment(VerticalAlignment.CENTER);
            texte = ligne(Color.WHITE, police(false, 10, SLATE_800), HorizontalAlignment.LEFT);
            texteZebre = ligne(SLATE_50, police(false, 10, SLATE_800), HorizontalAlignment.LEFT);
            code = ligne(Color.WHITE, police(true, 10, NAVY), HorizontalAlignment.LEFT);
            codeZebre = ligne(SLATE_50, police(true, 10, NAVY), HorizontalAlignment.LEFT);
            montant = ligne(Color.WHITE, police(true, 10, SLATE_800), HorizontalAlignment.RIGHT);
            montant.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
            montantZebre = ligne(SLATE_50, police(true, 10, SLATE_800), HorizontalAlignment.RIGHT);
            montantZebre.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
            centre = ligne(Color.WHITE, police(false, 10, SLATE_800), HorizontalAlignment.CENTER);
            centreZebre = ligne(SLATE_50, police(false, 10, SLATE_800), HorizontalAlignment.CENTER);
            totalLibelle = style(SLATE_800, police(true, 10, Color.WHITE), HorizontalAlignment.RIGHT, false);
            totalMontant = style(SLATE_800, police(true, 10, Color.WHITE), HorizontalAlignment.RIGHT, false);
            totalMontant.setDataFormat(wb.createDataFormat().getFormat("#,##0\" FCFA\""));
        }

        XSSFFont police(boolean gras, int taille, Color c) {
            XSSFFont f = wb.createFont();
            f.setFontName("Calibri");
            f.setBold(gras);
            f.setFontHeightInPoints((short) taille);
            f.setColor(couleur(c));
            return f;
        }

        XSSFCellStyle style(Color fond, XSSFFont police, HorizontalAlignment alignement, boolean retour) {
            XSSFCellStyle st = wb.createCellStyle();
            st.setFillForegroundColor(couleur(fond));
            st.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            st.setFont(police);
            st.setAlignment(alignement);
            st.setVerticalAlignment(VerticalAlignment.CENTER);
            st.setWrapText(retour);
            return st;
        }

        XSSFCellStyle ligne(Color fond, XSSFFont police, HorizontalAlignment alignement) {
            XSSFCellStyle st = style(fond, police, alignement, true);
            st.setVerticalAlignment(VerticalAlignment.TOP);
            bordureBas(st);
            return st;
        }

        void bordureBas(XSSFCellStyle st) {
            st.setBorderBottom(BorderStyle.THIN);
            st.setBottomBorderColor(couleur(SLATE_200));
        }

        void cadre(XSSFCellStyle st, boolean haut, boolean bas) {
            if (haut) { st.setBorderTop(BorderStyle.THIN); st.setTopBorderColor(couleur(SLATE_200)); }
            if (bas) { st.setBorderBottom(BorderStyle.THIN); st.setBottomBorderColor(couleur(SLATE_200)); }
        }

        /** Grand chiffre d'une carte, dans la couleur d'accent de la carte */
        XSSFCellStyle carteValeur(Color accent) {
            return cache.computeIfAbsent("carte" + accent.getRGB(), k -> {
                XSSFCellStyle st = style(SLATE_50, police(true, 20, accent), HorizontalAlignment.LEFT, false);
                st.setIndention((short) 1);
                return st;
            });
        }

        /** Pastille de statut (fond doux, texte soutenu) */
        XSSFCellStyle statut(Statut s) {
            return cache.computeIfAbsent("statut" + s.fond().getRGB() + s.texte().getRGB(), k -> {
                XSSFCellStyle st = style(s.fond(), police(true, 9, s.texte()), HorizontalAlignment.CENTER, true);
                st.setVerticalAlignment(VerticalAlignment.TOP);
                st.setBorderBottom(BorderStyle.THIN);
                st.setBottomBorderColor(couleur(Color.WHITE));
                st.setBorderTop(BorderStyle.THIN);
                st.setTopBorderColor(couleur(Color.WHITE));
                return st;
            });
        }

        static XSSFColor couleur(Color c) {
            return new XSSFColor(new byte[]{(byte) c.getRed(), (byte) c.getGreen(), (byte) c.getBlue()}, null);
        }
    }

    private void feuilleSynthese(XSSFWorkbook wb, Styles s, Donnees d) {
        XSSFSheet sh = wb.createSheet("Synthèse");
        sh.setDisplayGridlines(false);
        for (int c = 0; c < 10; c++) sh.setColumnWidth(c, 15 * 256);
        sh.setColumnWidth(0, 3 * 256);

        // Bandeau
        Row r0 = ligne(sh, 0, 18);
        Row r1 = ligne(sh, 1, 40);
        Row r2 = ligne(sh, 2, 22);
        Row r3 = ligne(sh, 3, 14);
        for (int c = 0; c < 10; c++) {
            r0.createCell(c).setCellStyle(s.bandeau);
            r1.createCell(c).setCellStyle(s.bandeau);
            r2.createCell(c).setCellStyle(s.sousBandeau);
            r3.createCell(c).setCellStyle(s.bandeau);
        }
        XSSFCellStyle surTitre = s.style(NAVY, s.police(true, 9, new Color(0x34, 0xD3, 0x99)), HorizontalAlignment.LEFT, false);
        surTitre.setIndention((short) 1);
        r0.getCell(1).setCellValue("PLAN DE MITIGATION DES RISQUES");
        r0.getCell(1).setCellStyle(surTitre);
        r1.getCell(1).setCellValue(d.libelle().isEmpty() ? d.code() : d.libelle());
        r2.getCell(1).setCellValue(joindre("  ·  ", d.code(), d.unites(), d.ministere()));
        fusion(sh, 0, 0, 1, 9);
        fusion(sh, 1, 1, 1, 9);
        fusion(sh, 2, 2, 1, 9);
        Row filet = ligne(sh, 4, 4);
        for (int c = 0; c < 10; c++) filet.createCell(c).setCellStyle(s.accent);

        // Cartes d'indicateurs clés (5 cartes de 2 colonnes, en commençant colonne B)
        Object[][] cartes = {
                {"RISQUES COUVERTS", String.valueOf(d.risques().size()), "rattachés au plan", BLEU},
                {"ACTIONS", String.valueOf(d.actions().size()),
                        d.actions().stream().filter(LigneAction::ptar).count() + " inscrite(s) au PTAR", EMERALD},
                {"INDICATEURS", String.valueOf(d.indicateurs().size()), "de suivi", new Color(0x7C, 0x3A, 0xED)},
                {"COÛT ESTIMATIF", montant(d.coutTotal()), "FCFA", AMBRE},
                {"AVANCEMENT", d.avancement() + " %", "actions terminées", d.avancement() >= 100 ? EMERALD : SLATE_800},
        };
        Row lib = ligne(sh, 6, 20), val = ligne(sh, 7, 32), note = ligne(sh, 8, 18);
        // 5 cartes de 2 colonnes chacune entre B et K : on réduit l'espace en
        // utilisant les colonnes 1..9 (9 colonnes) -> cartes sur 1..2, 3..4, ...
        int col = 1;
        for (Object[] c : cartes) {
            int fin = Math.min(col + 1, 9);
            for (int k = col; k <= fin; k++) {
                lib.createCell(k).setCellStyle(s.carteLibelle);
                val.createCell(k).setCellStyle(s.carteValeur((Color) c[3]));
                note.createCell(k).setCellStyle(s.carteNote);
            }
            lib.getCell(col).setCellValue((String) c[0]);
            val.getCell(col).setCellValue((String) c[1]);
            note.getCell(col).setCellValue((String) c[2]);
            if (fin > col) {
                fusion(sh, 6, 6, col, fin);
                fusion(sh, 7, 7, col, fin);
                fusion(sh, 8, 8, col, fin);
            }
            col = fin + 1;
            if (col > 9) break;
        }
        sh.setColumnWidth(10, 15 * 256);

        // Informations générales
        int r = 10;
        Row t = ligne(sh, r++, 24);
        Cell ct = t.createCell(1);
        ct.setCellValue("Informations générales");
        ct.setCellStyle(s.titre);
        String[][] infos = {
                {"Code du plan", d.code()},
                {"Libellé", d.libelle()},
                {"Unité(s) administrative(s)", d.unites()},
                {"Ministère", d.ministere()},
                {"Statut", d.statutPlan().libelle()},
                {"Étape de validation", d.validation().libelle()},
                {"Date de création", d.dateCreation()},
                {"Description", d.description().isEmpty() ? "Aucune description." : d.description()},
                {"Document édité le", d.genereLe()},
        };
        for (String[] info : infos) {
            int lignes = Math.max(1, (int) Math.ceil(info[1].length() / 95.0)) + (int) info[1].chars().filter(ch -> ch == '\n').count();
            Row row = ligne(sh, r, Math.max(20, 15 * lignes));
            for (int c = 1; c <= 9; c++) row.createCell(c).setCellStyle(c <= 2 ? s.infoCle : s.infoValeur);
            row.getCell(1).setCellValue(info[0]);
            row.getCell(3).setCellValue(info[1]);
            fusion(sh, r, r, 1, 2);
            fusion(sh, r, r, 3, 9);
            r++;
        }

        miseEnPage(sh, false);
    }

    private void feuilleRisques(XSSFWorkbook wb, Styles s, Donnees d) {
        XSSFSheet sh = feuilleDonnees(wb, s, "Risques couverts", d, new int[]{14, 60, 42, 14},
                "Code", "Risque", "Processus", "UA");
        int r = 4;
        for (LigneRisque x : d.risques()) {
            boolean z = (r - 4) % 2 == 1;
            Row row = ligne(sh, r++, hauteur(x.libelle(), 60, x.processus(), 42));
            cell(row, 0, x.code(), z ? s.codeZebre : s.code);
            cell(row, 1, x.libelle(), z ? s.texteZebre : s.texte);
            cell(row, 2, x.processus(), z ? s.texteZebre : s.texte);
            cell(row, 3, x.unite(), z ? s.centreZebre : s.centre);
        }
        finTableau(sh, 4, r, 3, "Aucun risque rattaché à ce plan.", s);
    }

    private void feuilleActions(XSSFWorkbook wb, Styles s, Donnees d) {
        XSSFSheet sh = feuilleDonnees(wb, s, "Actions de maîtrise", d,
                new int[]{14, 52, 36, 24, 24, 16, 9, 15, 9, 14},
                "Code", "Action de maîtrise", "Risque", "Responsable", "Période", "Coût (FCFA)", "Poids", "Statut", "PTAR", "Mode");
        int r = 4;
        for (LigneAction a : d.actions()) {
            boolean z = (r - 4) % 2 == 1;
            Row row = ligne(sh, r++, hauteur(a.libelle(), 52, a.risque(), 36));
            cell(row, 0, a.code(), z ? s.codeZebre : s.code);
            cell(row, 1, a.libelle(), z ? s.texteZebre : s.texte);
            cell(row, 2, a.risque(), z ? s.texteZebre : s.texte);
            cell(row, 3, a.responsable(), z ? s.texteZebre : s.texte);
            cell(row, 4, a.periode(), z ? s.texteZebre : s.texte);
            Cell cout = row.createCell(5);
            if (a.cout() != null) cout.setCellValue(a.cout().doubleValue());
            cout.setCellStyle(z ? s.montantZebre : s.montant);
            cell(row, 6, a.poids() != null ? a.poids() + " %" : "", z ? s.centreZebre : s.centre);
            cell(row, 7, a.statut().libelle(), s.statut(a.statut()));
            cell(row, 8, a.ptar() ? "Oui" : "Non", z ? s.centreZebre : s.centre);
            cell(row, 9, a.mode(), z ? s.texteZebre : s.texte);
        }
        if (!d.actions().isEmpty()) {
            Row total = ligne(sh, r, 24);
            for (int c = 0; c <= 9; c++) total.createCell(c).setCellStyle(s.totalLibelle);
            total.getCell(0).setCellValue("Coût estimatif total");
            fusion(sh, r, r, 0, 4);
            Cell somme = total.getCell(5);
            somme.setCellFormula("SUM(F5:F" + r + ")");
            somme.setCellStyle(s.totalMontant);
            r++;
        }
        finTableau(sh, 4, d.actions().isEmpty() ? r : r - 1, 9, "Aucune action rattachée à ce plan.", s);
    }

    private void feuilleIndicateurs(XSSFWorkbook wb, Styles s, Donnees d) {
        XSSFSheet sh = feuilleDonnees(wb, s, "Indicateurs de suivi", d,
                new int[]{14, 52, 14, 18, 16, 14, 14, 14, 26},
                "Code", "Indicateur", "Action", "Unité", "Fréquence", "Cible", "Obtenue", "Échéance", "Statut");
        int r = 4;
        for (LigneIndicateur x : d.indicateurs()) {
            boolean z = (r - 4) % 2 == 1;
            Row row = ligne(sh, r++, hauteur(x.libelle(), 52, x.statut().libelle(), 26));
            cell(row, 0, x.code(), z ? s.codeZebre : s.code);
            cell(row, 1, x.libelle(), z ? s.texteZebre : s.texte);
            cell(row, 2, x.action(), z ? s.texteZebre : s.texte);
            cell(row, 3, x.unite(), z ? s.texteZebre : s.texte);
            cell(row, 4, x.frequence(), z ? s.texteZebre : s.texte);
            cell(row, 5, x.cible(), z ? s.centreZebre : s.centre);
            cell(row, 6, x.obtenue(), z ? s.centreZebre : s.centre);
            cell(row, 7, x.echeance(), z ? s.centreZebre : s.centre);
            cell(row, 8, x.statut().libelle(), s.statut(x.statut()));
        }
        finTableau(sh, 4, r, 8, "Aucun indicateur rattaché à ce plan.", s);
    }

    /** Feuille de données : titre, rappel du plan, entêtes figées */
    private XSSFSheet feuilleDonnees(XSSFWorkbook wb, Styles s, String nom, Donnees d, int[] largeurs, String... entetes) {
        XSSFSheet sh = wb.createSheet(nom);
        sh.setDisplayGridlines(false);
        for (int c = 0; c < largeurs.length; c++) sh.setColumnWidth(c, largeurs[c] * 256);
        Row t = ligne(sh, 0, 26);
        cell(t, 0, nom, s.titre);
        Row st = ligne(sh, 1, 16);
        cell(st, 0, joindre("  ·  ", "Plan " + d.code(), d.libelle(), d.unites()), s.sousTitre);
        Row e = ligne(sh, 3, 28);
        for (int c = 0; c < entetes.length; c++) cell(e, c, entetes[c].toUpperCase(Locale.FRENCH), s.entete);
        sh.createFreezePane(0, 4);
        miseEnPage(sh, true);
        sh.getPrintSetup().setLandscape(true);
        wb.setPrintArea(wb.getSheetIndex(sh), 0, entetes.length - 1, 0, Math.max(4, 200));
        sh.setRepeatingRows(new CellRangeAddress(3, 3, 0, entetes.length - 1));
        return sh;
    }

    private void finTableau(XSSFSheet sh, int debut, int fin, int derniereColonne, String messageVide, Styles s) {
        if (fin == debut) {
            Row row = ligne(sh, debut, 24);
            for (int c = 0; c <= derniereColonne; c++) row.createCell(c).setCellStyle(s.texte);
            row.getCell(0).setCellValue(messageVide);
            fusion(sh, debut, debut, 0, derniereColonne);
            return;
        }
        sh.setAutoFilter(new CellRangeAddress(3, fin - 1, 0, derniereColonne));
        sh.getWorkbook().setPrintArea(sh.getWorkbook().getSheetIndex(sh), 0, derniereColonne, 0, fin);
    }

    private static void miseEnPage(XSSFSheet sh, boolean paysage) {
        PrintSetup ps = sh.getPrintSetup();
        ps.setPaperSize(PrintSetup.A4_PAPERSIZE);
        ps.setLandscape(paysage);
        sh.setFitToPage(true);
        ps.setFitWidth((short) 1);
        ps.setFitHeight((short) 0);
        sh.setHorizontallyCenter(true);
        sh.getFooter().setLeft("SIGR · Plan de mitigation");
        sh.getFooter().setRight("Page &P / &N");
    }

    private static Row ligne(XSSFSheet sh, int index, float hauteur) {
        Row r = sh.getRow(index) != null ? sh.getRow(index) : sh.createRow(index);
        r.setHeightInPoints(hauteur);
        return r;
    }

    private static void cell(Row row, int col, String valeur, XSSFCellStyle style) {
        Cell c = row.createCell(col);
        c.setCellValue(valeur == null ? "" : valeur);
        c.setCellStyle(style);
    }

    private static void fusion(XSSFSheet sh, int r1, int r2, int c1, int c2) {
        if (r1 == r2 && c1 == c2) return;
        sh.addMergedRegion(new CellRangeAddress(r1, r2, c1, c2));
    }

    /** Hauteur de ligne selon le texte le plus long à replier (≈ 1,15 car./unité de largeur) */
    private static float hauteur(String a, int largeurA, String b, int largeurB) {
        int lignes = Math.max(lignesDe(a, largeurA), lignesDe(b, largeurB));
        return Math.max(22, 15f * lignes + 6);
    }

    private static int lignesDe(String t, int largeur) {
        if (t == null || t.isEmpty()) return 1;
        int total = 0;
        for (String morceau : t.split("\n")) total += Math.max(1, (int) Math.ceil(morceau.length() / (largeur * 1.1)));
        return total;
    }

    // =========================================================
    // LIBELLÉS ET COULEURS DES STATUTS
    // =========================================================

    private static Statut statutAction(StatutAction s) {
        if (s == null) return new Statut("Non renseigné", SLATE_500, GRIS_CLAIR);
        return switch (s) {
            case EN_COURS -> new Statut("En cours", BLEU, BLEU_CLAIR);
            case TERMINEE -> new Statut("Terminée", EMERALD, EMERALD_CLAIR);
            case EN_RETARD -> new Statut("En retard", ROUGE, ROUGE_CLAIR);
            case ANNULEE -> new Statut("Annulée", SLATE_500, GRIS_CLAIR);
        };
    }

    private static Statut statutPlan(StatutPlanMitigation s) {
        if (s == null) return new Statut("Non renseigné", SLATE_500, GRIS_CLAIR);
        return switch (s) {
            case PLANIFIE -> new Statut("Planifié", BLEU, BLEU_CLAIR);
            case EN_COURS -> new Statut("En cours", AMBRE, AMBRE_CLAIR);
            case TERMINE -> new Statut("Terminé", EMERALD, EMERALD_CLAIR);
            case CLOTURE -> new Statut("Clôturé", SLATE_500, GRIS_CLAIR);
        };
    }

    private static Statut etapeValidation(EtatValidation v) {
        EtapeValidation e = v != null ? v.getEtape() : null;
        if (e == null) return new Statut("Non transmis", SLATE_500, GRIS_CLAIR);
        return switch (e) {
            case FORMALISATION -> new Statut("En formalisation", SLATE_500, GRIS_CLAIR);
            case CCI -> new Statut("Chez le CCI", AMBRE, AMBRE_CLAIR);
            case RESPONSABLE -> new Statut("Chez le DG", AMBRE, AMBRE_CLAIR);
            case VALIDEE -> new Statut("Validé", EMERALD, EMERALD_CLAIR);
            default -> new Statut(e.name(), SLATE_500, GRIS_CLAIR);
        };
    }

    /** Statut calculé de l'indicateur (texte long) ramené à une pastille courte */
    private static Statut statutIndicateur(String s) {
        String t = s == null ? "" : s.toLowerCase(Locale.FRENCH);
        if (t.contains("atteint")) return new Statut("Objectif atteint", EMERALD, EMERALD_CLAIR);
        if (t.contains("dépassée") || t.contains("retard")) return new Statut("En retard", ROUGE, ROUGE_CLAIR);
        if (t.contains("attention") || t.contains("proche")) return new Statut("Échéance proche", AMBRE, AMBRE_CLAIR);
        if (t.contains("conformément") || t.contains("en cours")) return new Statut("Dans les délais", BLEU, BLEU_CLAIR);
        return new Statut("Suivi non renseigné", SLATE_500, GRIS_CLAIR);
    }

    private static String frequence(Frequence f) {
        if (f == null) return "";
        return switch (f) {
            case JOURNALIERE -> "Journalière";
            case HEBDOMADAIRE -> "Hebdomadaire";
            case MENSUELLE -> "Mensuelle";
            case TRIMESTRIELLE -> "Trimestrielle";
            case SEMESTRIELLE -> "Semestrielle";
            case ANNUELLE -> "Annuelle";
        };
    }

    // =========================================================
    // OUTILS
    // =========================================================

    private static String periode(LocalDate debut, LocalDate fin) {
        if (debut == null && fin == null) return "—";
        return (debut != null ? debut.format(FR) : "…") + " – " + (fin != null ? fin.format(FR) : "…");
    }

    private static String montant(BigDecimal m) {
        if (m == null) return "0";
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.FRENCH);
        sym.setGroupingSeparator(' ');
        return new DecimalFormat("#,##0", sym).format(m);
    }

    private static String texte(String v) {
        return v == null ? "" : v.trim();
    }

    private static String joindre(String sep, String... morceaux) {
        return Arrays.stream(morceaux).filter(m -> m != null && !m.isBlank()).collect(Collectors.joining(sep));
    }
}
