package com.example.SIGR.dto.response;

import com.example.SIGR.entity.StatutPlanMitigation;

import java.time.LocalDate;
import java.util.List;

public class PlanMitigationResponse {

    private String id;

    private String code;

    private String libelle;

    private String description;

    private LocalDate dateCreation;

    private StatutPlanMitigation statut;

    /**
     * Utilisation des CODES métier
     * au lieu des ids techniques.
     * Un plan de mitigation peut désormais couvrir plusieurs risques.
     */
    private List<String> codesRisques;

    private List<String> libellesRisques;

    public String getLibelle() {
        return libelle;
    }

    public PlanMitigationResponse(
            String id,
            String code,
            String libelle,
            String description,
            LocalDate dateCreation,
            StatutPlanMitigation statut,
            List<String> codesRisques,
            List<String> libellesRisques
    ) {
        this.id = id;
        this.code = code;
        this.libelle = libelle;
        this.description = description;
        this.dateCreation = dateCreation;
        this.statut = statut;
        this.codesRisques = codesRisques;
        this.libellesRisques = libellesRisques;
    }

    // ================= GETTERS =================

    public String getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public LocalDate getDateCreation() {
        return dateCreation;
    }

    public StatutPlanMitigation getStatut() {
        return statut;
    }

    public List<String> getCodesRisques() {
        return codesRisques;
    }

    public List<String> getLibellesRisques() {
        return libellesRisques;
    }

    // ================= CIRCUIT DE VALIDATION (IGF 2.3) =================

    private com.example.SIGR.entity.EtapeValidation etapeValidation;
    private com.example.SIGR.entity.AvisRisque avisValidation;
    private String motifValidation;
    private String emetteurAvis;
    private java.time.LocalDateTime dateDerniereEtape;

    public PlanMitigationResponse withValidation(com.example.SIGR.entity.EtatValidation etat) {
        this.etapeValidation = etat.getEtape();
        this.avisValidation = etat.getAvis();
        this.motifValidation = etat.getMotif();
        this.emetteurAvis = etat.getMatriculeEmetteurAvis();
        this.dateDerniereEtape = etat.getDateDerniereEtape();
        return this;
    }

    public com.example.SIGR.entity.EtapeValidation getEtapeValidation() { return etapeValidation; }
    public com.example.SIGR.entity.AvisRisque getAvisValidation() { return avisValidation; }
    public String getMotifValidation() { return motifValidation; }
    public String getEmetteurAvis() { return emetteurAvis; }
    public java.time.LocalDateTime getDateDerniereEtape() { return dateDerniereEtape; }

    // ================= PÉRIMÈTRE (processus et UA des risques couverts) =================

    private List<String> codesProcessus;
    private List<String> libellesProcessus;
    private List<String> codesUnites;
    private List<String> libellesUnites;

    public PlanMitigationResponse withPerimetre(List<String> codesProcessus, List<String> libellesProcessus,
                                                List<String> codesUnites, List<String> libellesUnites) {
        this.codesProcessus = codesProcessus;
        this.libellesProcessus = libellesProcessus;
        this.codesUnites = codesUnites;
        this.libellesUnites = libellesUnites;
        return this;
    }

    public List<String> getCodesProcessus() { return codesProcessus; }
    public List<String> getLibellesProcessus() { return libellesProcessus; }
    public List<String> getCodesUnites() { return codesUnites; }
    public List<String> getLibellesUnites() { return libellesUnites; }

    // ================= COÛT DU PLAN (INStaD n° 6) =================

    /** Une ligne de la rubrique « Coût » : une action à incidence financière */
    public record LigneCout(
            String codeAction,
            String libelleAction,
            java.math.BigDecimal montant,
            String sourceFinancement,
            String ligneBudgetaire,
            String responsable,
            LocalDate echeance,
            Boolean inscritPta
    ) {}

    private java.math.BigDecimal coutTotal = java.math.BigDecimal.ZERO;
    private java.math.BigDecimal coutInscritPta = java.math.BigDecimal.ZERO;
    private int nbActionsIncidenceFinanciere;
    private List<LigneCout> lignesCout = List.of();

    public PlanMitigationResponse withCout(List<LigneCout> lignes) {
        this.lignesCout = lignes;
        this.nbActionsIncidenceFinanciere = lignes.size();
        this.coutTotal = lignes.stream().map(LigneCout::montant)
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        this.coutInscritPta = lignes.stream().filter(l -> Boolean.TRUE.equals(l.inscritPta()))
                .map(LigneCout::montant).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        return this;
    }

    public java.math.BigDecimal getCoutTotal() { return coutTotal; }
    public java.math.BigDecimal getCoutInscritPta() { return coutInscritPta; }
    public int getNbActionsIncidenceFinanciere() { return nbActionsIncidenceFinanciere; }
    public List<LigneCout> getLignesCout() { return lignesCout; }
}
