package com.example.SIGR.services;

import com.example.SIGR.dto.response.PreuveIndicateurResponse;
import com.example.SIGR.entity.PreuveIndicateur;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface PreuveIndicateurService {

    List<PreuveIndicateurResponse> lister(String codeIndicateur);

    /**
     * Toutes les preuves visibles par l'utilisateur (périmètre de ses
     * indicateurs), avec leur contexte ; filtrables par plan ou par action.
     */
    List<com.example.SIGR.dto.response.PreuveIndicateurDetailResponse> listerTout(String codePlan, String codeAction);

    PreuveIndicateurResponse deposer(String codeIndicateur, MultipartFile fichier, String description);

    PreuveIndicateur telecharger(String codeIndicateur, String idPreuve);

    void supprimer(String codeIndicateur, String idPreuve);
}
