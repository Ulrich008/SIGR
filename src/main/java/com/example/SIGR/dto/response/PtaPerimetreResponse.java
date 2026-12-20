package com.example.SIGR.dto.response;

import java.util.List;

/** Ministères et UA pour lesquels l'utilisateur peut générer un PTAR */
public record PtaPerimetreResponse(String code, String sigle, String nom, List<Unite> unites) {

    public record Unite(String code, String libelle) {
    }
}
