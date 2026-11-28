package com.example.SIGR.dto.response.externe;

import java.time.LocalDate;

/** Entrée du plan d'audit exposée à SIGCRAI (IGF 2.4) */
public record PlanAuditExterne(
        String code,
        String libelle,
        LocalDate dateCreation,
        String codeUnite,
        String libelleUnite,
        String codeMinistere,
        String codeProcessus,
        String codeRisque,
        String auditPropose,
        String typeRevue,
        String objectifAudit,
        String effetAuditIndicatif,
        String recommandation,
        String statutSuivi
) {
}
