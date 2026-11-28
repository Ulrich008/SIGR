package com.example.SIGR.entity;

/**
 * Éléments soumis au circuit de validation (IGF 2.3), dans l'ordre des
 * validations successives : processus, risques identifiés, évaluations,
 * plans de mitigation (actions + indicateurs). Porte les libellés et les
 * types de notification propres à chaque élément.
 */
public enum TypeElementCircuit {

    PROCESSUS("Processus", "le processus", false,
            TypeNotification.PROCESSUS_EN_ATTENTE_VALIDATION,
            TypeNotification.PROCESSUS_DECISION_VALIDATION),

    RISQUE("Risque", "le risque", false,
            TypeNotification.RISQUE_EN_ATTENTE_VALIDATION,
            TypeNotification.RISQUE_DECISION_VALIDATION),

    EVALUATION("Évaluation", "l'évaluation", true,
            TypeNotification.EVALUATION_EN_ATTENTE_VALIDATION,
            TypeNotification.EVALUATION_DECISION_VALIDATION),

    PLAN_MITIGATION("Plan de mitigation", "le plan de mitigation", false,
            TypeNotification.PLAN_MITIGATION_EN_ATTENTE_VALIDATION,
            TypeNotification.PLAN_MITIGATION_DECISION_VALIDATION);

    private final String nom;
    private final String article;
    private final boolean feminin;
    private final TypeNotification typeEnAttente;
    private final TypeNotification typeDecision;

    TypeElementCircuit(String nom, String article, boolean feminin,
                       TypeNotification typeEnAttente, TypeNotification typeDecision) {
        this.nom = nom;
        this.article = article;
        this.feminin = feminin;
        this.typeEnAttente = typeEnAttente;
        this.typeDecision = typeDecision;
    }

    /** "Processus", "Évaluation"... */
    public String getNom() { return nom; }

    /** "le processus", "l'évaluation"... */
    public String getArticle() { return article; }

    /** Accord des participes : "validé" / "validée" */
    public String accorder(String participe) {
        return feminin ? participe + "e" : participe;
    }

    /** "Ce processus", "Cette évaluation"... */
    public String getDemonstratif() {
        return (feminin ? "Cette " : "Ce ") + nom.toLowerCase();
    }

    /** "il" / "elle" */
    public String getPronom() {
        return feminin ? "elle" : "il";
    }

    public TypeNotification getTypeEnAttente() { return typeEnAttente; }
    public TypeNotification getTypeDecision() { return typeDecision; }
}
