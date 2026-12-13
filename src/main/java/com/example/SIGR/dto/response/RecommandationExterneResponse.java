package com.example.SIGR.dto.response;

import com.example.SIGR.entity.PrioriteRecommandation;
import com.example.SIGR.entity.SourceRecommandation;
import com.example.SIGR.entity.StatutSuiviRecommandation;

import java.time.LocalDate;

public record RecommandationExterneResponse(
        String code,
        SourceRecommandation source,
        String libelleSource,
        String reference,
        String mission,
        LocalDate dateRapport,
        String constat,
        String recommandation,
        PrioriteRecommandation priorite,
        String codeUnite,
        String libelleUnite,
        String responsable,
        LocalDate echeance,
        /** Échéance dépassée sans que la recommandation soit réalisée */
        boolean enRetard,
        StatutSuiviRecommandation statutSuivi,
        String commentaireSuivi,
        LocalDate dateSuivi,
        String creePar,
        java.time.LocalDateTime dateCreation
) {
}
