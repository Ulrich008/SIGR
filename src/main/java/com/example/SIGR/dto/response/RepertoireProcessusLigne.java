package com.example.SIGR.dto.response;

import com.example.SIGR.entity.TypeProcessus;

/**
 * Une ligne du répertoire des processus / répertoire synoptique des risques
 * (observation INStaD n° 3) :
 *
 *   UA principale (SGM) | processus principal | UA parent (DG / direction
 *   centrale) | processus management | direction opérationnelle |
 *   processus métier ou support | risque | criticité (résiduelle)
 *
 * Les processus principal et management sont les processus de type
 * PILOTAGE portés respectivement par l'UA principale et par l'UA parent.
 * Les colonnes vides (null) signifient « sans objet » pour la ligne.
 */
public record RepertoireProcessusLigne(
        String codeMinistere,
        String nomMinistere,

        String codeUaPrincipale,
        String libelleUaPrincipale,
        String processusPrincipal,

        String codeUaParent,
        String libelleUaParent,
        String processusManagement,

        String codeDirection,
        String libelleDirection,

        String codeProcessus,
        String libelleProcessus,
        TypeProcessus typeProcessus,
        String pilote,

        String codeRisque,
        String libelleRisque,
        Integer scoreResiduel,
        Integer rangPriorite,
        String criticite
) {
}
