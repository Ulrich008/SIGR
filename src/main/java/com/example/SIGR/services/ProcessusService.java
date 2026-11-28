package com.example.SIGR.services;

import com.example.SIGR.dto.request.ProcessusRequest;
import com.example.SIGR.dto.response.ProcessusResponse;

import java.util.List;

public interface ProcessusService {

    ProcessusResponse create(ProcessusRequest request);

    ProcessusResponse getByCode(String code);

    List<ProcessusResponse> getAll();

    ProcessusResponse updateByCode(String code, ProcessusRequest request);

    void deleteByCode(String code);

    /** IGF 2.3 : transmission au CCI par le Manager Risque */
    ProcessusResponse transmettre(String code);

    /** IGF 2.3 : avis du CCI ou du DG */
    ProcessusResponse validerAvis(String code, com.example.SIGR.dto.request.AvisRisqueRequest request);
}
