package com.example.SIGR.services;

import com.example.SIGR.dto.request.AvisRisqueRequest;
import com.example.SIGR.entity.*;
import com.example.SIGR.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Règles communes du circuit de validation (IGF 2.3), appliquées aux
 * processus, évaluations et plans de mitigation — le risque applique les
 * mêmes règles sur ses colonnes historiques (RisqueServiceImpl).
 *
 *   Manager Risque (FORMALISATION) -[transmet]-> CCI (pré-validation)
 *   -[valide]-> Responsable Risque = DG (validation) -[valide]-> VALIDEE
 *
 * - Différer / Rejeter (CCI ou DG, motif obligatoire) : retour en
 *   FORMALISATION chez le Manager Risque.
 * - Pendant la validation (CCI ou DG), l'élément n'est pas modifiable.
 * - Modifier un élément validé le ramène en FORMALISATION : il doit être
 *   retransmis (une validation porte sur un contenu précis).
 * - Chaque transmission et chaque avis est notifié au CCI et au Manager
 *   Risque (et au DG quand c'est à lui de valider).
 */
@Service
public class CircuitValidationService {

    private static final Logger log = LoggerFactory.getLogger(CircuitValidationService.class);

    private final NotificationService notificationService;

    public CircuitValidationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** Transmission du Manager Risque au CCI */
    public void transmettre(TypeElementCircuit type, EtatValidation etat) {

        if (!SecurityUtils.hasAuthority("SUPER_ADMIN")
                && !SecurityUtils.hasAuthority("MANAGER_RISQUE")) {
            throw new AccessDeniedException(
                    "Seul le Manager Risque peut transmettre " + type.getArticle() + " au CCI"
            );
        }

        if (etat.getEtape() != EtapeValidation.FORMALISATION) {
            throw new RuntimeException(
                    type.getDemonstratif() + " n'est pas en formulation : " + type.getPronom()
                            + " est déjà dans le circuit de validation ou " + type.accorder("validé") + "."
            );
        }

        etat.setEtape(EtapeValidation.CCI)
                .setAvis(AvisRisque.EN_ATTENTE);
    }

    /**
     * Avis du CCI (étape CCI) ou du DG (étape RESPONSABLE).
     *
     * @return l'étape à laquelle l'avis a été rendu (pour les notifications)
     */
    public EtapeValidation rendreAvis(TypeElementCircuit type, EtatValidation etat, AvisRisqueRequest request) {

        EtapeValidation etapeActuelle = etat.getEtape();

        if (!etat.estEnCoursDeValidation()) {
            throw new RuntimeException(
                    type.getDemonstratif() + " n'attend aucun avis (en formulation ou déjà "
                            + type.accorder("validé") + ")."
            );
        }

        if (!SecurityUtils.hasAuthority("SUPER_ADMIN")) {
            boolean autorise = etapeActuelle == EtapeValidation.CCI
                    ? SecurityUtils.hasAuthority("CCI")
                    : SecurityUtils.hasAuthority("RESPONSABLE_RISQUES");
            if (!autorise) {
                throw new AccessDeniedException("Ce dossier n'est pas à votre étape de validation");
            }
        }

        if (request.getAvis() == null || request.getAvis() == AvisRisque.EN_ATTENTE) {
            throw new RuntimeException("Avis invalide : choisissez Valider, Différer ou Rejeter");
        }

        boolean motifRequis = request.getAvis() == AvisRisque.DIFFERE
                || request.getAvis() == AvisRisque.REJETE;
        if (motifRequis && (request.getMotif() == null || request.getMotif().isBlank())) {
            throw new RuntimeException("Le motif est obligatoire en cas de différé ou de rejet");
        }

        etat.setAvis(request.getAvis())
                .setMotif(request.getMotif())
                .setMatriculeEmetteurAvis(SecurityUtils.getCurrentUser());

        if (request.getAvis() == AvisRisque.VALIDE) {
            etat.setEtape(etapeActuelle == EtapeValidation.CCI
                    ? EtapeValidation.RESPONSABLE
                    : EtapeValidation.VALIDEE);
        } else {
            etat.setEtape(EtapeValidation.FORMALISATION);
        }

        return etapeActuelle;
    }

    /** Refuse toute modification pendant la validation (CCI ou DG) */
    public void verifierModifiable(TypeElementCircuit type, EtatValidation etat) {
        if (etat.estEnCoursDeValidation() && !SecurityUtils.hasAuthority("SUPER_ADMIN")) {
            throw new RuntimeException(
                    type.getDemonstratif() + " est en cours de validation (CCI ou DG) : " + type.getPronom()
                            + " ne peut pas être " + type.accorder("modifié") + " pour le moment."
            );
        }
    }

    /**
     * À appeler après une modification du contenu : un élément validé
     * revient en formulation et devra être retransmis.
     */
    public void apresModification(EtatValidation etat) {
        if (etat.estValide()) {
            etat.setEtape(EtapeValidation.FORMALISATION)
                    .setAvis(null)
                    .setMotif(null);
        }
    }

    /**
     * La décision est déjà enregistrée : un échec d'envoi de notification
     * (SMTP indisponible...) ne doit pas la faire échouer.
     */
    public void notifier(TypeElementCircuit type, String code, String libelle, Processus processus,
                         EtapeValidation etapeDeDepart, AvisRisque avis, String motif) {
        try {
            notificationService.notifierCircuit(type, code, libelle, processus, etapeDeDepart, avis, motif);
        } catch (Exception e) {
            log.warn("Notification du circuit de validation impossible pour {} {}", type, code, e);
        }
    }
}
