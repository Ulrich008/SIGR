package com.example.SIGR.dto.response;

import com.example.SIGR.entity.TypeProcessus;

public class ProcessusResponse {

    private String id;
    private String code;

    private String libelle;
    private String finalite;

    private TypeProcessus typeProcessus;

    private String idUnite;
    private String nomUnite;

    private String idProprietaire;
    private String nomProprietaire;

    public ProcessusResponse(
            String id,
            String code,
            String libelle,
            String finalite,
            TypeProcessus typeProcessus,
            String idUnite,
            String nomUnite,
            String idProprietaire,
            String nomProprietaire
    ) {
        this.id = id;
        this.code = code;
        this.libelle = libelle;
        this.finalite = finalite;
        this.typeProcessus = typeProcessus;
        this.idUnite = idUnite;
        this.nomUnite = nomUnite;
        this.idProprietaire = idProprietaire;
        this.nomProprietaire = nomProprietaire;
    }

    public String getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getLibelle() {
        return libelle;
    }

    public String getFinalite() {
        return finalite;
    }

    public TypeProcessus getTypeProcessus() {
        return typeProcessus;
    }

    public String getIdUnite() {
        return idUnite;
    }

    public String getNomUnite() {
        return nomUnite;
    }

    public String getIdProprietaire() {
        return idProprietaire;
    }

    public String getNomProprietaire() {
        return nomProprietaire;
    }

    // ================= CIRCUIT DE VALIDATION (IGF 2.3) =================

    private com.example.SIGR.entity.EtapeValidation etapeValidation;
    private com.example.SIGR.entity.AvisRisque avisValidation;
    private String motifValidation;
    private String emetteurAvis;
    private java.time.LocalDateTime dateDerniereEtape;

    public ProcessusResponse withValidation(com.example.SIGR.entity.EtatValidation etat) {
        this.etapeValidation = etat.getEtape();
        this.avisValidation = etat.getAvis();
        this.motifValidation = etat.getMotif();
        this.emetteurAvis = etat.getMatriculeEmetteurAvis();
        this.dateDerniereEtape = etat.getDateDerniereEtape();
        return this;
    }

    public com.example.SIGR.entity.EtapeValidation getEtapeValidation() { return etapeValidation; }
    public com.example.SIGR.entity.AvisRisque getAvisValidation() { return avisValidation; }
    public String getMotifValidation() { return motifValidation; }
    public String getEmetteurAvis() { return emetteurAvis; }
    public java.time.LocalDateTime getDateDerniereEtape() { return dateDerniereEtape; }
}
