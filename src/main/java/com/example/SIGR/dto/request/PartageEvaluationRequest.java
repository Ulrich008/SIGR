package com.example.SIGR.dto.request;

import com.example.SIGR.entity.TypeTransfert;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Partage d'une évaluation avec une autre structure : une structure du
 * système (codeUniteDestinataire) ou une structure extérieure saisie
 * librement (structureExterne), l'un ou l'autre.
 */
public record PartageEvaluationRequest(
        String codeUniteDestinataire,
        @Size(max = 255, message = "Le nom de la structure ne doit pas dépasser 255 caractères") String structureExterne,
        @NotNull(message = "Choisissez un transfert global ou partiel") TypeTransfert typeTransfert,
        /** Transfert partiel : bonnes pratiques inexistantes transférées */
        List<String> pratiques,
        LocalDate echeance,
        @Size(max = 1000, message = "Le message ne doit pas dépasser 1000 caractères") String message
) {
}
