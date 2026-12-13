package com.example.SIGR.dto.response;

import com.example.SIGR.entity.StatutPartage;
import com.example.SIGR.entity.TypeTransfert;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Partage d'une évaluation. Contient le résumé de l'évaluation : la
 * structure destinataire peut appartenir à un autre ministère et ne pas
 * avoir accès à la fiche complète.
 */
public record PartageEvaluationResponse(
        String code,
        StatutPartage statut,
        String libelleStatut,
        // Évaluation et risque partagés
        String codeEvaluation,
        String codeRisque,
        String libelleRisque,
        String libelleProcessus,
        Integer scoreInherent,
        Integer scoreResiduel,
        String strategie,
        // Structures
        String codeUniteOrigine,
        String libelleUniteOrigine,
        String sigleMinistereOrigine,
        String codeUniteDestinataire,
        String libelleUniteDestinataire,
        String sigleMinistereDestinataire,
        /** Destinataire hors du système (libelleUniteDestinataire = nom saisi) */
        boolean externe,
        // Contenu du partage
        TypeTransfert typeTransfert,
        String libelleTypeTransfert,
        List<String> pratiquesTransferees,
        List<PiecePartageResponse> pieces,
        LocalDate echeance,
        String message,
        String partagePar,
        String nomPartagePar,
        LocalDateTime datePartage,
        // Réponse
        String reponduPar,
        String nomReponduPar,
        LocalDateTime dateReponse,
        String commentaireReponse,
        // Droits de l'utilisateur courant
        boolean peutRepondre,
        boolean peutAnnuler
) {
}
