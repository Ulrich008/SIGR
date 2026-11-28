package com.example.SIGR.dto.response.externe;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Entrée du registre des risques exposée à SIGCRAI (IGF 2.4) */
public record RisqueRegistreExterne(
        String code,
        String libelle,
        String typeRisque,
        String finalite,
        List<String> causes,
        List<String> consequences,
        List<String> bonnesPratiques,
        String statut,
        String strategie,
        String etapeValidation,
        LocalDate dateIdentification,
        String codeProcessus,
        String libelleProcessus,
        String codeUnite,
        String libelleUnite,
        String codeMinistere,
        String sigleMinistere,
        DerniereEvaluation derniereEvaluation
) {
    public record DerniereEvaluation(
            String code,
            Integer impactInherent,
            Integer probabiliteInherente,
            Integer scoreInherent,
            Integer prevention,
            Integer protection,
            Integer scoreResiduel,
            Integer rangPriorite,
            LocalDateTime dateEvaluation
    ) {
    }
}
