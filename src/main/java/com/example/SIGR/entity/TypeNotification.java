package com.example.SIGR.entity;

public enum TypeNotification {
    RISQUE_SANS_MITIGATION,
    RISQUE_SANS_ACTIONS_EN_COURS,
    INDICATEUR_SEUIL_DEPASSE,
    INDICATEUR_ECHEANCE_PROCHE,
    RISQUE_EN_ATTENTE_VALIDATION,
    RISQUE_EN_ATTENTE_TRANSMISSION,
    // IGF 2.3 — décision rendue dans le circuit de validation d'un risque
    // (pré-validation CCI, validation DG, différé, rejet)
    RISQUE_DECISION_VALIDATION,
    // IGF 1.5 — délais et incidence financière des actions de mitigation
    ACTION_ECHEANCE_PROCHE,
    ACTION_EN_RETARD,
    ACTION_FINANCIERE_HORS_PTA,
    // IGF 2.3 — circuit étendu aux processus, évaluations et plans de
    // mitigation, puis validation globale du bloc (CCI -> DG -> SGM/CMMR)
    PROCESSUS_EN_ATTENTE_VALIDATION,
    PROCESSUS_DECISION_VALIDATION,
    EVALUATION_EN_ATTENTE_VALIDATION,
    EVALUATION_DECISION_VALIDATION,
    PLAN_MITIGATION_EN_ATTENTE_VALIDATION,
    PLAN_MITIGATION_DECISION_VALIDATION,
    BLOC_EN_ATTENTE_VALIDATION,
    BLOC_DECISION_VALIDATION,
    // DGI — escalade d'une action en retard persistant, et relance des
    // recommandations de contrôle interne dont les actions correctives sont échues
    ACTION_ESCALADE,
    RECOMMANDATION_CI_ECHUE
}
