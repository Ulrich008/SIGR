package com.example.SIGR.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * DGI : journal de sécurité, en ajout seul. Trace les changements
 * d'habilitation (auteur, date, nature), les connexions et les
 * consultations / modifications des données personnelles des agents.
 * Les matricules sont conservés en texte pour que le journal survive à la
 * suppression d'un compte.
 */
@Entity
@Table(name = "journal_securite", indexes = {
        @Index(name = "idx_journal_cible", columnList = "matricule_cible"),
        @Index(name = "idx_journal_date", columnList = "date_evenement")
})
public class JournalSecurite {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_journal", updatable = false, nullable = false)
    private String id;

    @Column(name = "date_evenement", nullable = false, updatable = false)
    private LocalDateTime date;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_evenement", length = 50, nullable = false, updatable = false)
    private TypeEvenementSecurite type;

    /** Agent à l'origine de l'action (null : action anonyme, ex. échec de connexion) */
    @Column(name = "matricule_auteur", length = 50, updatable = false)
    private String matriculeAuteur;

    /** Compte concerné */
    @Column(name = "matricule_cible", length = 50, updatable = false)
    private String matriculeCible;

    /** Ministère du compte concerné, pour limiter la consultation de l'administrateur */
    @Column(name = "code_ministere", length = 50, updatable = false)
    private String codeMinistere;

    @Column(name = "details", length = 2000, updatable = false)
    private String details;

    @Column(name = "adresse_ip", length = 64, updatable = false)
    private String adresseIp;

    protected JournalSecurite() {}

    public JournalSecurite(TypeEvenementSecurite type, String matriculeAuteur, String matriculeCible,
                           String codeMinistere, String details, String adresseIp) {
        this.date = LocalDateTime.now();
        this.type = type;
        this.matriculeAuteur = matriculeAuteur;
        this.matriculeCible = matriculeCible;
        this.codeMinistere = codeMinistere;
        this.details = details != null && details.length() > 2000 ? details.substring(0, 2000) : details;
        this.adresseIp = adresseIp;
    }

    public String getId() { return id; }
    public LocalDateTime getDate() { return date; }
    public TypeEvenementSecurite getType() { return type; }
    public String getMatriculeAuteur() { return matriculeAuteur; }
    public String getMatriculeCible() { return matriculeCible; }
    public String getCodeMinistere() { return codeMinistere; }
    public String getDetails() { return details; }
    public String getAdresseIp() { return adresseIp; }
}
