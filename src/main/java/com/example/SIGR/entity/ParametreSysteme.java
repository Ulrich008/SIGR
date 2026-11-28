package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import jakarta.persistence.*;
import org.hibernate.envers.Audited;

/**
 * Paramètre système réglable par l'administrateur (DGI) : délais de
 * session, seuils de relance, etc. Valeur stockée en texte, interprétée
 * par ParametreSystemeService selon la clé.
 */
@Entity
@Table(name = "parametre_systeme")
@Audited
public class ParametreSysteme extends Auditable {

    @Id
    @Column(name = "cle", length = 80)
    private String cle;

    @Column(name = "valeur", length = 255, nullable = false)
    private String valeur;

    @Column(name = "libelle", length = 255)
    private String libelle;

    @Column(name = "description", length = 500)
    private String description;

    public ParametreSysteme() {}

    public ParametreSysteme(String cle, String valeur, String libelle, String description) {
        this.cle = cle;
        this.valeur = valeur;
        this.libelle = libelle;
        this.description = description;
    }

    public String getCle() { return cle; }
    public String getValeur() { return valeur; }
    public void setValeur(String valeur) { this.valeur = valeur; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
