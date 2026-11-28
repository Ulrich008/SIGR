package com.example.SIGR.dto.response;

import java.util.List;

/**
 * DGI (import de fichiers existants) : rapport d'analyse ou d'import.
 * L'import est « tout ou rien » : tant qu'une anomalie subsiste, rien
 * n'est enregistré.
 */
public record ImportRapportResponse(
        String type,
        boolean simulation,
        int totalLignes,
        int lignesValides,
        int importees,
        List<Anomalie> anomalies,
        List<String> codesCrees
) {
    public record Anomalie(int ligne, String colonne, String message) {}
}
