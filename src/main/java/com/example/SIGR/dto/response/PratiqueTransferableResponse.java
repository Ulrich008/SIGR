package com.example.SIGR.dto.response;

/**
 * Bonne pratique inexistante d'une évaluation, candidate au transfert
 * partiel. Si elle est déjà confiée (partage en attente, accepté ou
 * transmis), transfereeA donne le destinataire.
 */
public record PratiqueTransferableResponse(String libelle, boolean transferee, String transfereeA) {
}
