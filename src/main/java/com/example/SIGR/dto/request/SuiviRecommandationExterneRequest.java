package com.example.SIGR.dto.request;

import com.example.SIGR.entity.StatutSuiviRecommandation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Mise à jour du suivi d'une recommandation externe */
public record SuiviRecommandationExterneRequest(
        @NotNull(message = "Le statut de suivi est obligatoire") StatutSuiviRecommandation statutSuivi,
        @Size(max = 1000, message = "Le commentaire ne doit pas dépasser 1000 caractères") String commentaire
) {
}
