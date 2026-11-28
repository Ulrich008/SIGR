package com.example.SIGR.dto.response;

import java.time.LocalDateTime;

/**
 * Preuve avec son contexte (indicateur, plan, action, processus), pour les
 * vues transversales : écran « Preuves des indicateurs », détail d'un plan
 * ou d'une action. Sans le contenu du fichier.
 */
public record PreuveIndicateurDetailResponse(
        String id,
        String nomFichier,
        String typeMime,
        Long taille,
        String description,
        LocalDateTime dateDepot,
        String matriculeDeposant,
        String nomDeposant,
        String codeIndicateur,
        String libelleIndicateur,
        String codeProcessus,
        String libelleProcessus,
        String codePlan,
        String libellePlan,
        String codeAction,
        String libelleAction
) {
}
