package com.example.SIGR.dto.response;

import com.example.SIGR.entity.EtatPerformance;
import com.example.SIGR.entity.ModeCalculMaitrise;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Plan de Travail Annuel relatif aux risques (canevas INStaD) :
 * ministère → UA → processus → risque → actions de mitigation.
 */
public record PtaResponse(
        int annee,
        String codeMinistere,
        String sigleMinistere,
        String nomMinistere,
        /** UA choisie ; nulle = toutes les UA du périmètre */
        String codeUnite,
        List<Unite> unites,
        /** Total des montants programmés, en milliers de FCFA */
        BigDecimal montantTotal,
        int nombreActions,
        /** Risques du périmètre écartés : acceptables (faibles) ou non encore évalués */
        int nombreRisquesExclus
) {
    /** Niveau du risque d'après sa dernière évaluation (rang de priorité) */
    public static String libelleNiveau(Integer rang) {
        if (rang == null) return null;
        return rang >= 3 ? "Élevé" : rang == 2 ? "Moyen" : "Acceptable";
    }

    public record Unite(String code, String libelle, List<Processus> processus) {
    }

    public record Processus(String code, String libelle, String finalite, List<Risque> risques) {
    }

    public record Risque(
            /** Numéro dans le PTAR : code du processus + rang du risque (ex. P_DGB001.1) */
            String numero,
            String code,
            String libelle,
            /** 3 = élevé, 2 = moyen (dernière évaluation) */
            Integer rangPriorite,
            String niveau,
            ModeCalculMaitrise modePoidsActions,
            /** Somme des poids des actions non annulées du risque */
            Double sommePoids,
            /** Faux en mode pondéré si la somme des poids ne vaut pas 100 % */
            boolean poidsValides,
            List<Action> actions
    ) {
    }

    public record Action(
            String code,
            String libelle,
            String codeBudgetaire,
            /** En milliers de FCFA */
            BigDecimal montantProgramme,
            LocalDate dateDebut,
            LocalDate dateFin,
            Double poids,
            Integer prevuT1,
            Integer prevuT2,
            Integer prevuT3,
            Integer prevuT4,
            String uaResponsable,
            String responsable,
            List<String> indicateurs,
            Integer valeurPrevue,
            Integer valeurRealisee,
            Double ppg,
            EtatPerformance etatPerformance,
            String libelleEtatPerformance,
            String modeExecution,
            String commentaireEcart
    ) {
    }
}
