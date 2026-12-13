package com.example.SIGR.entity;

/** Suite donnée au partage d'une évaluation */
public enum StatutPartage {
    EN_ATTENTE("En attente de réponse"),
    ACCEPTE("Accepté"),
    REFUSE("Refusé"),
    ANNULE("Annulé"),
    /** Structure hors du système : le transfert est enregistré sans réponse dans SIGR */
    TRANSMIS("Transmis");

    private final String libelle;

    StatutPartage(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
