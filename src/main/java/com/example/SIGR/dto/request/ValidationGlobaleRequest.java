package com.example.SIGR.dto.request;

/**
 * Ouverture d'un bloc de consolidation par le CCI (IGF 2.3).
 * codeMinistere n'est utilisé que par le SUPER_ADMIN : les autres profils
 * consolident toujours leur propre ministère.
 */
public class ValidationGlobaleRequest {

    private String libelle;
    private Integer annee;
    private String codeMinistere;

    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }

    public Integer getAnnee() { return annee; }
    public void setAnnee(Integer annee) { this.annee = annee; }

    public String getCodeMinistere() { return codeMinistere; }
    public void setCodeMinistere(String codeMinistere) { this.codeMinistere = codeMinistere; }
}
