package com.example.SIGR.dto.response;

import java.time.LocalDateTime;

/** Métadonnées d'une preuve (sans le contenu du fichier). */
public record PreuveIndicateurResponse(
        String id,
        String nomFichier,
        String typeMime,
        Long taille,
        String description,
        LocalDateTime dateDepot,
        String matriculeDeposant,
        String nomDeposant
) {
}
