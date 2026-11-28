package com.example.SIGR.services;

import com.example.SIGR.dto.response.NotificationResponse;

import java.util.List;

public interface NotificationService {

    /**
     * Détecte les situations à notifier (risques non gérés, indicateurs
     * proches de leur seuil, risques en attente de validation) et
     * persiste une notification par destinataire concerné — en évitant
     * les doublons tant qu'une notification identique n'a pas été lue.
     * Retourne uniquement les notifications nouvellement créées lors de
     * cet appel (utile pour ne notifier par email que les nouveautés).
     */
    List<NotificationResponse> genererNotifications();

    /**
     * Notifie immédiatement les acteurs du circuit de validation d'un risque
     * après une transmission ou un avis (observation IGF 2.3) :
     * - transmission (depuis FORMALISATION) : le CCI, pour pré-validation ;
     * - pré-validation CCI : le Responsable Risque (DG) pour validation et
     *   le Manager Risque pour information ; différé / rejet : le Manager ;
     * - avis du DG (validé, différé ou rejeté) : le CCI et le Manager.
     * Les notifications « en attente » de l'étape qui vient d'être traitée
     * sont marquées comme lues.
     *
     * @param etapeDeDepart étape du risque AVANT l'action
     * @param avis          avis rendu, ou null pour une transmission
     */
    /** Circuit de validation (IGF 2.3) d'un processus, évaluation ou plan */
    void notifierCircuit(
            com.example.SIGR.entity.TypeElementCircuit type,
            String code,
            String libelleElement,
            com.example.SIGR.entity.Processus processus,
            com.example.SIGR.entity.EtapeValidation etapeDeDepart,
            com.example.SIGR.entity.AvisRisque avis,
            String motif
    );

    /** Validation globale du bloc consolidé (IGF 2.3) : CCI -> DG -> SGM / CMMR */
    void notifierCircuitBloc(
            com.example.SIGR.entity.ValidationGlobale bloc,
            com.example.SIGR.entity.EtapeBloc etapeDeDepart,
            com.example.SIGR.entity.AvisRisque avis
    );

    void notifierCircuitRisque(
            com.example.SIGR.entity.Risque risque,
            com.example.SIGR.entity.EtapeValidation etapeDeDepart,
            com.example.SIGR.entity.AvisRisque avis
    );

    List<NotificationResponse> listerPourAgent(String matricule);

    long compterNonLuesPourAgent(String matricule);

    NotificationResponse obtenirParId(String id, String matricule);

    NotificationResponse marquerCommeLue(String id, String matricule);

    void marquerToutesCommeLues(String matricule);
}
