package com.example.SIGR.dto.response.externe;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Plan de mitigation et ses actions, exposés à SIGCRAI (IGF 2.4) */
public record PlanMitigationExterne(
        String code,
        String libelle,
        String description,
        LocalDate dateCreation,
        String statut,
        List<String> codesRisques,
        String codeMinistere,
        List<ActionExterne> actions
) {
    public record ActionExterne(
            String code,
            List<String> libelles,
            String codeRisque,
            String bonnePratique,
            LocalDate dateDebut,
            LocalDate dateFin,
            String statut,
            BigDecimal coutEstimatif,
            Boolean inscritPta,
            String matriculeResponsable,
            String nomResponsable
    ) {
    }
}
