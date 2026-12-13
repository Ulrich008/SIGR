package com.example.SIGR.dto.response;

/** Pièce justificative d'un partage, sans son contenu */
public record PiecePartageResponse(String id, String codePartage, String nomFichier, String typeMime, Long taille) {
}
