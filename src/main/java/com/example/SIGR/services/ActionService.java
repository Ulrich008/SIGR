package com.example.SIGR.services;

import com.example.SIGR.dto.request.ActionRequest;
import com.example.SIGR.dto.response.ActionResponse;

import java.util.List;

public interface ActionService {

    ActionResponse create(ActionRequest request);

    ActionResponse getByCode(String code);

    List<ActionResponse> getAll();

    /** Pondération actuelle des actions d'un risque (formulaire d'action) */
    com.example.SIGR.dto.response.PonderationActionsResponse ponderation(String codeRisque);

    ActionResponse update(String id, ActionRequest request);

    void delete(String id);
}