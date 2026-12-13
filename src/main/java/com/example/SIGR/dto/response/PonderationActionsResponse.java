package com.example.SIGR.dto.response;

import com.example.SIGR.entity.ModeCalculMaitrise;

import java.util.List;

/** Pondération des actions (non annulées) d'un risque */
public record PonderationActionsResponse(ModeCalculMaitrise modePoidsActions, List<ActionPoids> actions) {

    public record ActionPoids(String code, String libelle, Integer poids) {
    }
}
