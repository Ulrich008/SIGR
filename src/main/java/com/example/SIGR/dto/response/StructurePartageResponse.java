package com.example.SIGR.dto.response;

/** Structure pouvant recevoir le partage d'une évaluation */
public record StructurePartageResponse(
        String code,
        String libelle,
        String codeMinistere,
        String sigleMinistere
) {
}
