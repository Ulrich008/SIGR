package com.example.SIGR.dto.response;

public record CategorieRisqueResponse(
        String code,
        String libelle,
        String description,
        boolean actif,
        String codeMinistere,
        String libelleMinistere,
        String codeUniteSuivi,
        String libelleUniteSuivi,
        long nbRisques
) {}
