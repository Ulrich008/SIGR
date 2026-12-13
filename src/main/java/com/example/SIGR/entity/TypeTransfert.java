package com.example.SIGR.entity;

/** Étendue du transfert d'un risque à une autre structure */
public enum TypeTransfert {
    /** Tout le risque est confié à la structure destinataire */
    GLOBAL("Transfert global"),
    /** Seules certaines bonnes pratiques inexistantes sont confiées */
    PARTIEL("Transfert partiel");

    private final String libelle;

    TypeTransfert(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
