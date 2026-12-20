package com.example.SIGR.entity;

/** Mode d'exécution d'une action de mitigation (colonne du PTAR) */
public enum ModeExecution {
    /** L'exécution est faite par l'UA elle-même */
    DIRECT("Direct"),
    /** L'exécution est confiée à un prestataire */
    INDIRECT("Indirect");

    private final String libelle;

    ModeExecution(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
