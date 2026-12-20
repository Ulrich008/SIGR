package com.example.SIGR.dto.response;

import com.example.SIGR.entity.StatutAction;

import java.time.LocalDate;
import java.util.List;

public class ActionResponse {

    private String code;
    private List<String> libelles;
    private LocalDate dateDebut;
    private LocalDate dateFin;

    private StatutAction statut;

    /**
     * Références métier uniquement
     */
    private String codePlan;
    private String codeRisque;
    private String bonnePratique;

    private String matriculeResponsable;
    private String nomResponsable;
    private java.math.BigDecimal coutEstimatif;
    private String sourceFinancement;
    private String ligneBudgetaire;

    public String getSourceFinancement() { return sourceFinancement; }
    public ActionResponse setSourceFinancement(String v) { this.sourceFinancement = v; return this; }
    public String getLigneBudgetaire() { return ligneBudgetaire; }
    public ActionResponse setLigneBudgetaire(String v) { this.ligneBudgetaire = v; return this; }
    private Boolean inscritPta;
    private boolean incidenceFinanciere;

    // ================= PROGRAMMATION PTAR =================
    private com.example.SIGR.entity.ModeCalculMaitrise modePoidsActions;
    private String codeBudget;

    public String getCodeBudget() { return codeBudget; }
    public ActionResponse setCodeBudget(String v) { this.codeBudget = v; return this; }
    /** Poids saisi (mode PONDERE) */
    private Integer poids;
    /** Poids retenu : saisi en mode PONDERE, 100 / n en mode LINEAIRE */
    private Double poidsEffectif;
    private Integer tauxPrevuT1;
    private Integer tauxPrevuT2;
    private Integer tauxPrevuT3;
    private Integer tauxPrevuT4;
    private com.example.SIGR.entity.ModeExecution modeExecution;
    private Integer valeurPrevue;
    private Integer valeurRealisee;
    private Double ppg;
    private com.example.SIGR.entity.EtatPerformance etatPerformance;
    private String libelleEtatPerformance;
    private String commentaireEcart;

    public com.example.SIGR.entity.ModeCalculMaitrise getModePoidsActions() { return modePoidsActions; }
    public ActionResponse setModePoidsActions(com.example.SIGR.entity.ModeCalculMaitrise v) { this.modePoidsActions = v; return this; }
    public Integer getPoids() { return poids; }
    public ActionResponse setPoids(Integer v) { this.poids = v; return this; }
    public Double getPoidsEffectif() { return poidsEffectif; }
    public ActionResponse setPoidsEffectif(Double v) { this.poidsEffectif = v; return this; }
    public Integer getTauxPrevuT1() { return tauxPrevuT1; }
    public ActionResponse setTauxPrevuT1(Integer v) { this.tauxPrevuT1 = v; return this; }
    public Integer getTauxPrevuT2() { return tauxPrevuT2; }
    public ActionResponse setTauxPrevuT2(Integer v) { this.tauxPrevuT2 = v; return this; }
    public Integer getTauxPrevuT3() { return tauxPrevuT3; }
    public ActionResponse setTauxPrevuT3(Integer v) { this.tauxPrevuT3 = v; return this; }
    public Integer getTauxPrevuT4() { return tauxPrevuT4; }
    public ActionResponse setTauxPrevuT4(Integer v) { this.tauxPrevuT4 = v; return this; }
    public com.example.SIGR.entity.ModeExecution getModeExecution() { return modeExecution; }
    public ActionResponse setModeExecution(com.example.SIGR.entity.ModeExecution v) { this.modeExecution = v; return this; }
    public Integer getValeurPrevue() { return valeurPrevue; }
    public ActionResponse setValeurPrevue(Integer v) { this.valeurPrevue = v; return this; }
    public Integer getValeurRealisee() { return valeurRealisee; }
    public ActionResponse setValeurRealisee(Integer v) { this.valeurRealisee = v; return this; }
    public Double getPpg() { return ppg; }
    public ActionResponse setPpg(Double v) { this.ppg = v; return this; }
    public com.example.SIGR.entity.EtatPerformance getEtatPerformance() { return etatPerformance; }
    public ActionResponse setEtatPerformance(com.example.SIGR.entity.EtatPerformance v) { this.etatPerformance = v; return this; }
    public String getLibelleEtatPerformance() { return libelleEtatPerformance; }
    public ActionResponse setLibelleEtatPerformance(String v) { this.libelleEtatPerformance = v; return this; }
    public String getCommentaireEcart() { return commentaireEcart; }
    public ActionResponse setCommentaireEcart(String v) { this.commentaireEcart = v; return this; }

    public ActionResponse(
            String code,
            List<String> libelles,
            LocalDate dateDebut,
            LocalDate dateFin,
            StatutAction statut,
            String codePlan,
            String codeRisque,
            String bonnePratique,
            String matriculeResponsable,
            String nomResponsable
    ) {
        this.code = code;
        this.libelles = libelles;
        this.dateDebut = dateDebut;
        this.dateFin = dateFin;
        this.statut = statut;
        this.codePlan = codePlan;
        this.codeRisque = codeRisque;
        this.bonnePratique = bonnePratique;
        this.matriculeResponsable = matriculeResponsable;
        this.nomResponsable = nomResponsable;
    }

    // ================= GETTERS =================

    public String getCode() {
        return code;
    }

    public List<String> getLibelles() {
        return libelles;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public LocalDate getDateFin() {
        return dateFin;
    }

    public StatutAction getStatut() {
        return statut;
    }

    public String getCodePlan() {
        return codePlan;
    }

    public String getCodeRisque() {
        return codeRisque;
    }

    public String getBonnePratique() {
        return bonnePratique;
    }

    public String getMatriculeResponsable() {
        return matriculeResponsable;
    }

    public String getNomResponsable() {
        return nomResponsable;
    }

    public java.math.BigDecimal getCoutEstimatif() {
        return coutEstimatif;
    }

    public ActionResponse setCoutEstimatif(java.math.BigDecimal coutEstimatif) {
        this.coutEstimatif = coutEstimatif;
        return this;
    }

    public Boolean getInscritPta() {
        return inscritPta;
    }

    public ActionResponse setInscritPta(Boolean inscritPta) {
        this.inscritPta = inscritPta;
        return this;
    }

    public boolean isIncidenceFinanciere() {
        return incidenceFinanciere;
    }

    public ActionResponse setIncidenceFinanciere(boolean incidenceFinanciere) {
        this.incidenceFinanciere = incidenceFinanciere;
        return this;
    }
}
