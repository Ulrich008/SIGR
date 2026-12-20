package com.example.SIGR.services;

import com.example.SIGR.dto.response.PtaResponse;
import com.example.SIGR.entity.EtatPerformance;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mise en forme du PTAR selon le canevas : mêmes colonnes, mêmes couleurs
 * de lignes (UA saumon, processus vert, risque gris), en Excel et en PDF.
 */
@Service
public class PtaExportService {

    static final String[] COLONNES = {
            "Code budgétaire", "Résultats/Actions/Activité/Tâches", "Montant programmé (en millier de FCFA)",
            "Période d'exécution", "Poids (%)", "PREVU T1", "PREVU T2", "PREVU T3", "PREVU T4",
            "UA responsables", "Indicateurs", "PPG Valeurs cibles", "Mode d'exécution", "Commentaires sur les écarts"
    };
    private static final int NB = COLONNES.length;
    private static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // Couleurs du canevas
    private static final Color GRIS_ENTETE = new Color(0xD9, 0xD9, 0xD9);
    private static final Color SAUMON = new Color(0xFC, 0xE4, 0xD6);
    private static final Color VERT = new Color(0xA9, 0xD0, 0x8E);
    private static final Color GRIS_RISQUE = new Color(0xD9, 0xD9, 0xD9);
    private static final Color PPG_ATTEINT = new Color(0xC6, 0xEF, 0xCE);
    private static final Color PPG_NON_ATTEINT = new Color(0xFF, 0xC7, 0xCE);
    private static final Color PPG_EN_COURS = new Color(0xDD, 0xEB, 0xF7);

    static final String NOTE_PPG = "PPG Valeurs cibles : Performance physique globale = Valeur réalisée / Valeur physique prévue "
            + "(somme des taux prévus des trimestres), plafonnée à 1. PPG = 1 : atteint ; PPG < 1 : non atteint, ou en cours si la date butoir n'est pas encore venue.";
    static final String NOTE_MODE = "Mode d'exécution : Direct si l'exécution est faite par l'UA même ; Indirect si l'exécution est faite par un prestataire.";

    // ================= MODÈLE DE LIGNES COMMUN =================

    private enum Genre { MINISTERE, UNITE, PROCESSUS, OBJECTIF, RISQUE, ACTION, TOTAL }

    private record Ligne(Genre genre, String[] valeurs, EtatPerformance etat) {
    }

    private List<Ligne> lignes(PtaResponse pta) {
        List<Ligne> l = new ArrayList<>();
        l.add(new Ligne(Genre.MINISTERE, ligneVide("", "Ministère : " + nomMinistere(pta)), null));
        for (PtaResponse.Unite u : pta.unites()) {
            l.add(new Ligne(Genre.UNITE, ligneVide(u.code(), u.libelle()), null));
            for (PtaResponse.Processus p : u.processus()) {
                l.add(new Ligne(Genre.PROCESSUS, ligneVide(p.code(), "Processus : " + p.libelle()), null));
                l.add(new Ligne(Genre.OBJECTIF, ligneVide("", "Objectif intermédiaire / Finalité : " + vide(p.finalite())), null));
                for (PtaResponse.Risque r : p.risques()) {
                    String[] v = ligneVide(r.numero(), "Intitulé du risque : " + r.libelle());
                    if (r.niveau() != null) v[2] = "Niveau : " + r.niveau();
                    v[4] = r.modePoidsActions() != null && r.modePoidsActions().name().equals("PONDERE") ? "Pondéré" : "Linéaire";
                    if (!r.poidsValides()) {
                        v[13] = "Poids à revoir : somme " + nombre(r.sommePoids()) + " % (doit être 100 %, chaque action pondérée)";
                    }
                    l.add(new Ligne(Genre.RISQUE, v, null));
                    int k = 0;
                    for (PtaResponse.Action a : r.actions()) {
                        l.add(new Ligne(Genre.ACTION, new String[]{
                                vide(a.codeBudgetaire()),
                                "Action de mitigation " + (++k) + " : " + a.libelle(),
                                a.montantProgramme() != null ? montant(a.montantProgramme()) : "",
                                periode(a.dateDebut(), a.dateFin()),
                                a.poids() != null ? nombre(a.poids()) : "",
                                taux(a.prevuT1()), taux(a.prevuT2()), taux(a.prevuT3()), taux(a.prevuT4()),
                                vide(a.uaResponsable()),
                                String.join("\n", a.indicateurs()),
                                a.ppg() != null ? nombre(a.ppg()) + " · " + a.libelleEtatPerformance() : "",
                                vide(a.modeExecution()),
                                vide(a.commentaireEcart())
                        }, a.etatPerformance()));
                    }
                }
            }
        }
        String[] total = ligneVide("", "Total");
        total[2] = montant(pta.montantTotal());
        l.add(new Ligne(Genre.TOTAL, total, null));
        return l;
    }

    // ================= EXCEL =================

    public byte[] excel(PtaResponse pta) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("PTAR " + pta.annee());
            int[] largeurs = {16, 52, 14, 22, 9, 9, 9, 9, 9, 22, 28, 16, 12, 28};
            for (int i = 0; i < NB; i++) sheet.setColumnWidth(i, largeurs[i] * 256);

            Font gras = wb.createFont();
            gras.setBold(true);
            Font titreFont = wb.createFont();
            titreFont.setBold(true);
            titreFont.setFontHeightInPoints((short) 14);

            CellStyle titre = wb.createCellStyle();
            titre.setFont(titreFont);
            titre.setAlignment(HorizontalAlignment.CENTER);
            CellStyle sousTitre = wb.createCellStyle();
            sousTitre.setAlignment(HorizontalAlignment.CENTER);

            int r = 0;
            Row t = sheet.createRow(r++);
            t.setHeightInPoints(22);
            t.createCell(0).setCellValue("Plan de Travail Annuel Relatif aux Risques — Année : " + pta.annee());
            t.getCell(0).setCellStyle(titre);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, NB - 1));
            Row st = sheet.createRow(r++);
            st.createCell(0).setCellValue(nomMinistere(pta));
            st.getCell(0).setCellStyle(sousTitre);
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, NB - 1));
            r++;

            XSSFCellStyle entete = style(wb, GRIS_ENTETE, gras, HorizontalAlignment.CENTER);
            Row h = sheet.createRow(r++);
            h.setHeightInPoints(42);
            for (int i = 0; i < NB; i++) {
                Cell c = h.createCell(i);
                c.setCellValue(COLONNES[i]);
                c.setCellStyle(entete);
            }
            sheet.createFreezePane(2, r);

            XSSFCellStyle sMinistere = style(wb, null, gras, HorizontalAlignment.LEFT);
            XSSFCellStyle sUnite = style(wb, SAUMON, gras, HorizontalAlignment.LEFT);
            XSSFCellStyle sProcessus = style(wb, VERT, gras, HorizontalAlignment.LEFT);
            XSSFCellStyle sObjectif = style(wb, SAUMON, gras, HorizontalAlignment.LEFT);
            XSSFCellStyle sRisque = style(wb, GRIS_RISQUE, gras, HorizontalAlignment.LEFT);
            XSSFCellStyle sAction = style(wb, null, null, HorizontalAlignment.LEFT);
            XSSFCellStyle sActionCentre = style(wb, null, null, HorizontalAlignment.CENTER);
            XSSFCellStyle sTotal = style(wb, GRIS_ENTETE, gras, HorizontalAlignment.LEFT);
            XSSFCellStyle ppgOk = style(wb, PPG_ATTEINT, gras, HorizontalAlignment.CENTER);
            XSSFCellStyle ppgKo = style(wb, PPG_NON_ATTEINT, gras, HorizontalAlignment.CENTER);
            XSSFCellStyle ppgCours = style(wb, PPG_EN_COURS, gras, HorizontalAlignment.CENTER);

            for (Ligne ligne : lignes(pta)) {
                Row row = sheet.createRow(r++);
                for (int i = 0; i < NB; i++) {
                    Cell c = row.createCell(i);
                    c.setCellValue(ligne.valeurs()[i]);
                    c.setCellStyle(switch (ligne.genre()) {
                        case MINISTERE -> sMinistere;
                        case UNITE -> sUnite;
                        case PROCESSUS -> sProcessus;
                        case OBJECTIF -> i == 1 ? sObjectif : sAction;
                        case RISQUE -> sRisque;
                        case TOTAL -> sTotal;
                        case ACTION -> i == 11 && ligne.etat() != null
                                ? (ligne.etat() == EtatPerformance.ATTEINT ? ppgOk : ligne.etat() == EtatPerformance.NON_ATTEINT ? ppgKo : ppgCours)
                                : (i >= 2 && i <= 8) || i == 12 ? sActionCentre : sAction;
                    });
                }
            }

            r++;
            sheet.createRow(r++).createCell(0).setCellValue(NOTE_PPG);
            sheet.createRow(r).createCell(0).setCellValue(NOTE_MODE);

            sheet.getPrintSetup().setLandscape(true);
            sheet.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
            sheet.setFitToPage(true);
            sheet.getPrintSetup().setFitWidth((short) 1);
            sheet.getPrintSetup().setFitHeight((short) 0);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Génération du PTAR (Excel) impossible.", e);
        }
    }

    private static XSSFCellStyle style(XSSFWorkbook wb, Color fond, Font police, HorizontalAlignment alignement) {
        XSSFCellStyle s = wb.createCellStyle();
        if (fond != null) {
            s.setFillForegroundColor(new XSSFColor(new byte[]{(byte) fond.getRed(), (byte) fond.getGreen(), (byte) fond.getBlue()}, null));
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        if (police != null) s.setFont(police);
        s.setAlignment(alignement);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setWrapText(true);
        s.setBorderTop(BorderStyle.THIN);
        s.setBorderBottom(BorderStyle.THIN);
        s.setBorderLeft(BorderStyle.THIN);
        s.setBorderRight(BorderStyle.THIN);
        return s;
    }

    // ================= PDF =================

    public byte[] pdf(PtaResponse pta) {
        Document doc = new Document(PageSize.A4.rotate(), 20, 20, 24, 24);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter.getInstance(doc, out);
            doc.open();

            com.lowagie.text.Font fTitre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            com.lowagie.text.Font fSous = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            com.lowagie.text.Font fEntete = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.5f);
            com.lowagie.text.Font fGras = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.5f);
            com.lowagie.text.Font fNormal = FontFactory.getFont(FontFactory.HELVETICA, 6.5f);
            com.lowagie.text.Font fNote = FontFactory.getFont(FontFactory.HELVETICA, 7, Color.DARK_GRAY);

            Paragraph titre = new Paragraph("Plan de Travail Annuel Relatif aux Risques — Année : " + pta.annee(), fTitre);
            titre.setAlignment(Element.ALIGN_CENTER);
            doc.add(titre);
            Paragraph sous = new Paragraph(nomMinistere(pta), fSous);
            sous.setAlignment(Element.ALIGN_CENTER);
            sous.setSpacingAfter(8);
            doc.add(sous);

            PdfPTable table = new PdfPTable(new float[]{7, 22, 7, 9, 4.5f, 4.5f, 4.5f, 4.5f, 4.5f, 9, 11, 7, 6, 11});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            for (String col : COLONNES) {
                table.addCell(cellule(col, fEntete, GRIS_ENTETE, Element.ALIGN_CENTER));
            }
            for (Ligne ligne : lignes(pta)) {
                for (int i = 0; i < NB; i++) {
                    String v = ligne.valeurs()[i];
                    switch (ligne.genre()) {
                        case MINISTERE -> table.addCell(cellule(v, fGras, null, Element.ALIGN_LEFT));
                        case UNITE -> table.addCell(cellule(v, fGras, SAUMON, Element.ALIGN_LEFT));
                        case PROCESSUS -> table.addCell(cellule(v, fGras, VERT, Element.ALIGN_LEFT));
                        case OBJECTIF -> table.addCell(cellule(v, fGras, i == 1 ? SAUMON : null, Element.ALIGN_LEFT));
                        case RISQUE -> table.addCell(cellule(v, fGras, GRIS_RISQUE, Element.ALIGN_LEFT));
                        case TOTAL -> table.addCell(cellule(v, fGras, GRIS_ENTETE, Element.ALIGN_LEFT));
                        case ACTION -> {
                            Color fond = i == 11 && ligne.etat() != null
                                    ? (ligne.etat() == EtatPerformance.ATTEINT ? PPG_ATTEINT
                                    : ligne.etat() == EtatPerformance.NON_ATTEINT ? PPG_NON_ATTEINT : PPG_EN_COURS)
                                    : null;
                            int align = (i >= 2 && i <= 8) || i == 11 || i == 12 ? Element.ALIGN_CENTER : Element.ALIGN_LEFT;
                            table.addCell(cellule(v, i == 11 ? fGras : fNormal, fond, align));
                        }
                    }
                }
            }
            doc.add(table);

            Paragraph n1 = new Paragraph(NOTE_PPG, fNote);
            n1.setSpacingBefore(8);
            doc.add(n1);
            doc.add(new Paragraph(NOTE_MODE, fNote));
            doc.close();
            return out.toByteArray();
        } catch (IOException | DocumentException e) {
            throw new RuntimeException("Génération du PTAR (PDF) impossible.", e);
        }
    }

    private static PdfPCell cellule(String texte, com.lowagie.text.Font police, Color fond, int alignement) {
        PdfPCell c = new PdfPCell(new Phrase(texte == null ? "" : texte, police));
        c.setHorizontalAlignment(alignement);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setPadding(3);
        c.setBorderColor(new Color(0x80, 0x80, 0x80));
        c.setBorderWidth(0.4f);
        if (fond != null) c.setBackgroundColor(fond);
        return c;
    }

    // ================= OUTILS =================

    private static String[] ligneVide(String code, String intitule) {
        String[] v = new String[NB];
        java.util.Arrays.fill(v, "");
        v[0] = vide(code);
        v[1] = vide(intitule);
        return v;
    }

    private static String nomMinistere(PtaResponse pta) {
        String nom = vide(pta.nomMinistere());
        return pta.sigleMinistere() != null && !pta.sigleMinistere().isBlank() && !pta.sigleMinistere().equals(nom)
                ? pta.sigleMinistere() + " — " + nom : nom;
    }

    private static String periode(LocalDate debut, LocalDate fin) {
        if (debut == null && fin == null) return "";
        return (debut != null ? FR.format(debut) : "…") + " – " + (fin != null ? FR.format(fin) : "…");
    }

    private static String taux(Integer t) {
        return t == null ? "" : t + " %";
    }

    private static String nombre(Double d) {
        if (d == null) return "";
        DecimalFormat f = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.FRANCE));
        return f.format(d);
    }

    private static String montant(BigDecimal m) {
        if (m == null) return "";
        DecimalFormatSymbols symboles = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        // Espace ordinaire : l'espace fine insécable n'existe pas dans les polices standard du PDF
        symboles.setGroupingSeparator(' ');
        return new DecimalFormat("#,##0.##", symboles).format(m);
    }

    private static String vide(String v) {
        return v == null ? "" : v.trim();
    }
}
