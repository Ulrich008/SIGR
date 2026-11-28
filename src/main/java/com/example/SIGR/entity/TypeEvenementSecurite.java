package com.example.SIGR.entity;

/**
 * DGI (profils et habilitations, données personnelles) : nature d'un
 * événement inscrit au journal de sécurité.
 */
public enum TypeEvenementSecurite {
    // Connexions
    CONNEXION_REUSSIE(false),
    CONNEXION_ECHOUEE(false),
    // Habilitations
    COMPTE_CREE(true),
    ROLE_MODIFIE(true),
    PROFIL_MODIFIE(true),
    UNITE_MODIFIEE(true),
    MINISTERE_MODIFIE(true),
    COMPTE_SUSPENDU(true),
    COMPTE_REACTIVE(true),
    COMPTE_REVOQUE(true),
    COMPTE_SUPPRIME(true),
    MOT_DE_PASSE_REINITIALISE(true),
    // Données personnelles
    DONNEES_PERSONNELLES_CONSULTEES(false),
    DONNEES_PERSONNELLES_MODIFIEES(false),
    DONNEES_PERSONNELLES_EXPORTEES(false);

    private final boolean habilitation;

    TypeEvenementSecurite(boolean habilitation) {
        this.habilitation = habilitation;
    }

    /** Vrai pour les changements d'habilitation (historique du compte) */
    public boolean isHabilitation() {
        return habilitation;
    }
}
