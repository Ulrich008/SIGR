package com.example.SIGR.entity;

import static com.example.SIGR.entity.CategorieNotification.ALERTE;
import static com.example.SIGR.entity.CategorieNotification.NOTIFICATION;

/**
 * Types de messages, chacun rattaché à sa catégorie (voir
 * {@link CategorieNotification}) : notification d'un événement, ou alerte
 * quand une action attendue n'est pas faite au-delà du délai d'alerte.
 */
public enum TypeNotification {

    // ===================== NOTIFICATIONS (événements) =====================

    // IGF 2.3 — circuit de validation : transmission à un profil, puis avis rendu
    RISQUE_EN_ATTENTE_VALIDATION(NOTIFICATION),
    RISQUE_DECISION_VALIDATION(NOTIFICATION),
    PROCESSUS_EN_ATTENTE_VALIDATION(NOTIFICATION),
    PROCESSUS_DECISION_VALIDATION(NOTIFICATION),
    EVALUATION_EN_ATTENTE_VALIDATION(NOTIFICATION),
    EVALUATION_DECISION_VALIDATION(NOTIFICATION),
    PLAN_MITIGATION_EN_ATTENTE_VALIDATION(NOTIFICATION),
    PLAN_MITIGATION_DECISION_VALIDATION(NOTIFICATION),
    // Validation globale du bloc consolidé (CCI -> DG -> SGM / CMMR)
    BLOC_EN_ATTENTE_VALIDATION(NOTIFICATION),
    BLOC_DECISION_VALIDATION(NOTIFICATION),
    // INStaD n° 4 — campagnes d'actualisation : lancement, clôture, rappels avant échéance
    CAMPAGNE_LANCEE(NOTIFICATION),
    CAMPAGNE_CLOTUREE(NOTIFICATION),
    CAMPAGNE_RELANCE(NOTIFICATION),
    // Partage d'une évaluation avec une autre structure (transfert d'une partie du risque)
    PARTAGE_EVALUATION_RECU(NOTIFICATION),
    PARTAGE_EVALUATION_REPONSE(NOTIFICATION),
    // Rappels avant échéance (rien n'est encore en retard)
    ACTION_ECHEANCE_PROCHE(NOTIFICATION),
    INDICATEUR_ECHEANCE_PROCHE(NOTIFICATION),

    // ===================== ALERTES (action attendue non faite) =====================

    /** Un élément attend l'avis du destinataire (CCI, DG, CMMR) depuis plus du délai */
    VALIDATION_EN_RETARD(ALERTE),
    /** Un élément différé ou rejeté n'a pas été corrigé et retransmis dans le délai */
    RISQUE_EN_ATTENTE_TRANSMISSION(ALERTE),
    CORRECTION_EN_RETARD(ALERTE),
    RISQUE_SANS_MITIGATION(ALERTE),
    RISQUE_SANS_ACTIONS_EN_COURS(ALERTE),
    INDICATEUR_SEUIL_DEPASSE(ALERTE),
    // IGF 1.5 — délais et incidence financière des actions de mitigation
    ACTION_EN_RETARD(ALERTE),
    ACTION_FINANCIERE_HORS_PTA(ALERTE),
    // DGI — escalade d'une action en retard persistant, recommandations CI échues
    ACTION_ESCALADE(ALERTE),
    RECOMMANDATION_CI_ECHUE(ALERTE),
    // INStaD n° 4 — campagne non lancée, ou échue avec des risques non réévalués
    CAMPAGNE_A_LANCER(ALERTE),
    CAMPAGNE_ECHUE(ALERTE);

    private final CategorieNotification categorie;

    TypeNotification(CategorieNotification categorie) {
        this.categorie = categorie;
    }

    public CategorieNotification getCategorie() {
        return categorie;
    }
}
