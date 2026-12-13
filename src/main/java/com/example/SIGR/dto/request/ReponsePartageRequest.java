package com.example.SIGR.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Réponse de la structure destinataire : accepter ou refuser la partie du risque confiée */
public record ReponsePartageRequest(
        @NotNull(message = "Indiquez si le partage est accepté ou refusé") Boolean accepte,
        @Size(max = 1000, message = "Le commentaire ne doit pas dépasser 1000 caractères") String commentaire
) {
}
