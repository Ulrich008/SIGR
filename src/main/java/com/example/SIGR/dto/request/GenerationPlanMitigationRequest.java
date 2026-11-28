package com.example.SIGR.dto.request;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Génération automatique d'un plan de mitigation : on ne saisit rien, on
 * choisit l'unité administrative, les processus, les actions et les
 * indicateurs. Libellé, description, date et risques couverts sont déduits.
 */
public record GenerationPlanMitigationRequest(
        /** Code ou identifiant de l'unité administrative (facultatif) */
        String codeUnite,
        @NotEmpty(message = "Choisissez au moins un processus") List<String> codesProcessus,
        @NotEmpty(message = "Choisissez au moins une action") List<String> codesActions,
        List<String> codesIndicateurs
) {
}
