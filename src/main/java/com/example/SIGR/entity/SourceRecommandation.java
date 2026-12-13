package com.example.SIGR.entity;

/**
 * Origine d'une recommandation importée d'un autre périmètre que le
 * contrôle interne ou l'audit interne du SIGR (observation INStaD n° 9).
 */
public enum SourceRecommandation {

    AUDIT_EXTERNE("Audit externe", "AEX"),
    IGFR("IGFR", "IGFR"),
    IGF("IGF", "IGF"),
    COUR_DES_COMPTES("Cour des comptes", "CDC"),
    PTF("PTF", "PTF");

    private final String libelle;
    private final String prefixe;

    SourceRecommandation(String libelle, String prefixe) {
        this.libelle = libelle;
        this.prefixe = prefixe;
    }

    public String getLibelle() { return libelle; }

    public String getPrefixe() { return prefixe; }
}
