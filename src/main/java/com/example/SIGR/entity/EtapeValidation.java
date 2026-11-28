package com.example.SIGR.entity;

/**
 * Étape actuelle du circuit de validation d'un risque (observation IGF 2.3) :
 *
 *   Manager Risque (FORMALISATION) -[transmet]-> CCI (pré-validation)
 *   -[valide]-> Responsable Risque = DG (validation) -[valide]-> VALIDEE
 *
 * - Le Manager Risque formule le risque puis le transmet au CCI.
 * - Le CCI et le Responsable Risque (DG) rendent chacun un avis :
 *   Valider / Différer / Rejeter (motif obligatoire pour les deux derniers).
 *   · Valider (CCI)          : passage à RESPONSABLE.
 *   · Valider (Responsable)  : passage à VALIDEE.
 *   · Différer ou Rejeter    : retour à FORMALISATION chez le Manager
 *     Risque, qui corrige puis retransmet. Un rejet n'est donc plus
 *     définitif.
 * - Chaque transmission et chaque avis est notifié aux acteurs du circuit
 *   (voir NotificationService.notifierCircuitRisque).
 */
public enum EtapeValidation {

    FORMALISATION,
    CCI,
    RESPONSABLE,
    VALIDEE,

    // ===== Valeurs de l'ancien circuit =====
    // Plus jamais attribuées. Conservées uniquement pour relire l'historique
    // (tables *_audit d'Envers) : un enum sans ces valeurs ferait échouer la
    // lecture des anciennes révisions. Les risques en cours sont migrés au
    // démarrage vers le nouveau circuit (DataInitializer.migrerCircuitValidation).

    /** @deprecated ancien circuit : relais du Manager Risque */
    @Deprecated MANAGER_RISQUE,
    /** @deprecated ancien circuit : relais du CCI vers le Responsable */
    @Deprecated CCI_VERS_RESPONSABLE,
    /** @deprecated ancien circuit : relais du CCI vers le CMMR */
    @Deprecated CCI_VERS_CMMR,
    /** @deprecated ancien circuit : validation finale par le CMMR */
    @Deprecated CMMR,
    /** @deprecated ancien circuit : rejet définitif (un rejet ramène désormais en formulation) */
    @Deprecated REJETEE
}
