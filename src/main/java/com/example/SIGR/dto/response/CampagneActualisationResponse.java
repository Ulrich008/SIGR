package com.example.SIGR.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Campagne semestrielle d'actualisation de la cartographie (INStaD n° 4) */
public record CampagneActualisationResponse(
        String code,
        String codeMinistere,
        String nomMinistere,
        Integer annee,
        Integer semestre,
        String libelle,
        LocalDate dateLancement,
        LocalDate dateLimite,
        String instructions,
        String statut,
        String noteReference,
        String noteNomFichier,
        Long noteTaille,
        String lancePar,
        LocalDateTime dateCloture,
        String cloturePar,
        int nbRisques,
        int nbActualises,
        int tauxActualisation,
        /** Jours restants avant la date limite (négatif si dépassée) ; null si clôturée */
        Long joursRestants,
        /** Lignes de suivi : état courant, ou version figée à la clôture. Null dans les listes. */
        List<Ligne> lignes
) {
    public record Ligne(
            String codeRisque,
            String libelleRisque,
            String codeProcessus,
            String libelleProcessus,
            String codeUnite,
            String libelleUnite,
            String proprietaire,
            LocalDate dateEvaluation,
            Integer scoreInherent,
            Integer scoreResiduel,
            String criticite,
            boolean actualise
    ) {}
}
