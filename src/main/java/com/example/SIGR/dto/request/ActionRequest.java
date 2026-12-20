package com.example.SIGR.dto.request;

import com.example.SIGR.entity.StatutAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public class ActionRequest {

    @NotEmpty(message = "Au moins un libellé est obligatoire")
    @Size(min = 1, message = "Au moins un libellé est obligatoire")
    private List<String> libelles;

    @NotNull(message = "La date de début est obligatoire")
    private LocalDate dateDebut;

    @NotNull(message = "La date de fin est obligatoire")
    private LocalDate dateFin;

    @NotNull(message = "Le statut est obligatoire")
    private StatutAction statut;


    /** Facultatif : le plan peut être généré plus tard à partir des actions */
    private String codePlan;

    @NotBlank(message = "Le code du risque est obligatoire")
    private String codeRisque;

    @NotBlank(message = "La bonne pratique est obligatoire")
    private String bonnePratique;

    @NotBlank(message = "Le matricule du responsable est obligatoire")
    private String matriculeResponsable;

    /** Budget prévu en FCFA (facultatif, IGF 1.5) */
    @jakarta.validation.constraints.PositiveOrZero(message = "Le coût estimatif ne peut pas être négatif")
    private java.math.BigDecimal coutEstimatif;

    /** Code budgétaire de l'action (PTAR) */
    @jakarta.validation.constraints.Size(max = 100, message = "Le code budget ne doit pas dépasser 100 caractères")
    private String codeBudget;

    public String getCodeBudget() { return codeBudget; }
    public ActionRequest setCodeBudget(String v) { this.codeBudget = v; return this; }

    /** Rubrique « Coût » (INStaD n° 6) */
    @jakarta.validation.constraints.Size(max = 255, message = "La source de financement ne doit pas dépasser 255 caractères")
    private String sourceFinancement;

    @jakarta.validation.constraints.Size(max = 255, message = "La ligne budgétaire ne doit pas dépasser 255 caractères")
    private String ligneBudgetaire;

    public String getSourceFinancement() { return sourceFinancement; }
    public ActionRequest setSourceFinancement(String v) { this.sourceFinancement = v; return this; }
    public String getLigneBudgetaire() { return ligneBudgetaire; }
    public ActionRequest setLigneBudgetaire(String v) { this.ligneBudgetaire = v; return this; }

    /** Budget inscrit au PTAR (IGF 1.5) */
    private Boolean inscritPta;

    // ================= PROGRAMMATION PTAR =================

    /** Pondération des actions du risque : LINEAIRE (défaut) ou PONDERE */
    private com.example.SIGR.entity.ModeCalculMaitrise modePoidsActions;

    /** Poids (%) de cette action, en mode PONDERE */
    @jakarta.validation.constraints.Min(value = 0, message = "Le poids doit être compris entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Le poids doit être compris entre 0 et 100")
    private Integer poids;

    /**
     * Mode PONDERE : poids (%) des autres actions du même risque, par code
     * d'action. La somme avec le poids de cette action doit valoir 100.
     */
    private java.util.Map<String, Integer> poidsAutresActions;

    @jakarta.validation.constraints.Min(value = 0, message = "Le taux du 1er trimestre doit être compris entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Le taux du 1er trimestre doit être compris entre 0 et 100")
    private Integer tauxPrevuT1;
    @jakarta.validation.constraints.Min(value = 0, message = "Le taux du 2e trimestre doit être compris entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Le taux du 2e trimestre doit être compris entre 0 et 100")
    private Integer tauxPrevuT2;
    @jakarta.validation.constraints.Min(value = 0, message = "Le taux du 3e trimestre doit être compris entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Le taux du 3e trimestre doit être compris entre 0 et 100")
    private Integer tauxPrevuT3;
    @jakarta.validation.constraints.Min(value = 0, message = "Le taux du 4e trimestre doit être compris entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Le taux du 4e trimestre doit être compris entre 0 et 100")
    private Integer tauxPrevuT4;

    private com.example.SIGR.entity.ModeExecution modeExecution;

    @jakarta.validation.constraints.Min(value = 0, message = "La valeur réalisée doit être comprise entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "La valeur réalisée doit être comprise entre 0 et 100")
    private Integer valeurRealisee;

    @jakarta.validation.constraints.Size(max = 1000, message = "Le commentaire sur les écarts ne doit pas dépasser 1000 caractères")
    private String commentaireEcart;

    public com.example.SIGR.entity.ModeCalculMaitrise getModePoidsActions() { return modePoidsActions; }
    public ActionRequest setModePoidsActions(com.example.SIGR.entity.ModeCalculMaitrise v) { this.modePoidsActions = v; return this; }
    public Integer getPoids() { return poids; }
    public ActionRequest setPoids(Integer v) { this.poids = v; return this; }
    public java.util.Map<String, Integer> getPoidsAutresActions() { return poidsAutresActions; }
    public ActionRequest setPoidsAutresActions(java.util.Map<String, Integer> v) { this.poidsAutresActions = v; return this; }
    public Integer getTauxPrevuT1() { return tauxPrevuT1; }
    public ActionRequest setTauxPrevuT1(Integer v) { this.tauxPrevuT1 = v; return this; }
    public Integer getTauxPrevuT2() { return tauxPrevuT2; }
    public ActionRequest setTauxPrevuT2(Integer v) { this.tauxPrevuT2 = v; return this; }
    public Integer getTauxPrevuT3() { return tauxPrevuT3; }
    public ActionRequest setTauxPrevuT3(Integer v) { this.tauxPrevuT3 = v; return this; }
    public Integer getTauxPrevuT4() { return tauxPrevuT4; }
    public ActionRequest setTauxPrevuT4(Integer v) { this.tauxPrevuT4 = v; return this; }
    public com.example.SIGR.entity.ModeExecution getModeExecution() { return modeExecution; }
    public ActionRequest setModeExecution(com.example.SIGR.entity.ModeExecution v) { this.modeExecution = v; return this; }
    public Integer getValeurRealisee() { return valeurRealisee; }
    public ActionRequest setValeurRealisee(Integer v) { this.valeurRealisee = v; return this; }
    public String getCommentaireEcart() { return commentaireEcart; }
    public ActionRequest setCommentaireEcart(String v) { this.commentaireEcart = v; return this; }



    public List<String> getLibelles() {
        return libelles;
    }

    public ActionRequest setLibelles(List<String> libelles) {
        this.libelles = libelles;
        return this;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public ActionRequest setDateDebut(LocalDate dateDebut) {
        this.dateDebut = dateDebut;
        return this;
    }

    public LocalDate getDateFin() {
        return dateFin;
    }

    public ActionRequest setDateFin(LocalDate dateFin) {
        this.dateFin = dateFin;
        return this;
    }

    public StatutAction getStatut() {
        return statut;
    }

    public ActionRequest setStatut(StatutAction statut) {
        this.statut = statut;
        return this;
    }

    public String getCodePlan() {
        return codePlan;
    }

    public ActionRequest setCodePlan(String codePlan) {
        this.codePlan = codePlan;
        return this;
    }

    public String getCodeRisque() {
        return codeRisque;
    }

    public ActionRequest setCodeRisque(String codeRisque) {
        this.codeRisque = codeRisque;
        return this;
    }

    public String getBonnePratique() {
        return bonnePratique;
    }

    public ActionRequest setBonnePratique(String bonnePratique) {
        this.bonnePratique = bonnePratique;
        return this;
    }

    public String getMatriculeResponsable() {
        return matriculeResponsable;
    }

    public ActionRequest setMatriculeResponsable(String matriculeResponsable) {
        this.matriculeResponsable = matriculeResponsable;
        return this;
    }

    public java.math.BigDecimal getCoutEstimatif() {
        return coutEstimatif;
    }

    public ActionRequest setCoutEstimatif(java.math.BigDecimal coutEstimatif) {
        this.coutEstimatif = coutEstimatif;
        return this;
    }

    public Boolean getInscritPta() {
        return inscritPta;
    }

    public ActionRequest setInscritPta(Boolean inscritPta) {
        this.inscritPta = inscritPta;
        return this;
    }
}
