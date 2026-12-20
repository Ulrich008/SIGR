package com.example.SIGR.services;

import com.example.SIGR.dto.request.EvaluationRequest;
import com.example.SIGR.dto.response.CartographieRisqueDetailResponse;
import com.example.SIGR.dto.response.EvaluationResponse;

import java.util.List;

public interface EvaluationService {

    // Création
    EvaluationResponse create(EvaluationRequest request);

    EvaluationResponse getByCode(String code)
            ;
    List<EvaluationResponse> getAll();

    /** Évaluations d'un risque, la plus récente en premier */
    List<EvaluationResponse> getByRisque(String codeRisque);

    EvaluationResponse update(String id, EvaluationRequest request);


    void delete(String id);

    List<CartographieRisqueDetailResponse> getCartographieDetail();

    /** IGF 2.3 : transmission au CCI par le Manager Risque */
    EvaluationResponse transmettre(String code);

    /** IGF 2.3 : avis du CCI ou du DG */
    EvaluationResponse validerAvis(String code, com.example.SIGR.dto.request.AvisRisqueRequest request);
}
