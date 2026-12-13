package com.example.SIGR.entity;

/**
 * Lecture de la Performance Physique Globale (PPG) d'une action :
 * PPG = valeur réalisée / valeur physique prévue.
 */
public enum EtatPerformance {
    /** PPG = 1 (la PPG est plafonnée à 1) */
    ATTEINT("Atteint"),
    /** PPG < 1 et la date butoir (date de fin) est passée */
    NON_ATTEINT("Non atteint"),
    /** PPG < 1 mais la date butoir n'est pas encore venue */
    EN_COURS("En cours");

    private final String libelle;

    EtatPerformance(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
