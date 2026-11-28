package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.envers.Audited;

import java.time.LocalDate;
import java.util.List;

@Entity
@Table(name = "agent")
@Audited
@FilterDef(name = "ministereFilter", parameters = @ParamDef(name = "codeMinistere", type = String.class))
@Filter(name = "ministereFilter", condition = "code_ministere = :codeMinistere")
public class Agent extends Auditable {

    /**
     * ID technique UUID
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_agent")
    private String id;

    /**
     * Matricule métier unique
     * Servira comme identifiant de connexion
     */
    @Column(name = "matricule_agent", length = 20, unique = true, nullable = false)
    private String matricule;

    /**
     * Mot de passe hashé
     */
    @JsonIgnore
    @Column(name = "password_agent", nullable = false)
    private String password;

    /**
     * Compte actif ou désactivé
     */
    @Column(name = "enabled_agent")
    private Boolean enabled = true;

    /**
     * DGI : révocation définitive du compte (départ, faute...). Contrairement
     * à la suspension (enabled=false), un compte révoqué ne peut plus être
     * réactivé.
     */
    @Column(name = "revoque")
    private Boolean revoque = false;

    @Column(name = "date_statut")
    private java.time.LocalDateTime dateStatut;

    /** Motif de la dernière suspension ou révocation */
    @Column(name = "motif_statut", length = 500)
    private String motifStatut;

    @Column(name = "numeronpi_agent", length = 20)
    private String npi;

    @Column(name = "nom_agent", length = 50)
    private String nom;

    @Column(name = "prenoms_agent", length = 100)
    private String prenoms;

    @Enumerated(EnumType.STRING)
    @Column(name = "sexe_agent", length = 10)
    private Sexe sexe;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_agent", length = 20, nullable = false)
    private Role role;

    @Column(name = "date_naissance")
    private LocalDate dateNaissance;

    @Column(name = "date_prise_service")
    private LocalDate datePriseService;

    /**
     * Adresse email optionnelle, utilisée pour l'envoi des notifications
     * critiques par email (voir NotificationServiceImpl / EmailService).
     * Optionnelle : un agent sans email reste notifié en in-app uniquement.
     */
    @Column(name = "email_agent", length = 150)
    private String email;

    /**
     * Plusieurs agents appartiennent à une unité administrative
     */
    @ManyToOne
    @JoinColumn(name = "id_unite")
    private UniteAdministrative unite;

    /**
     * Un agent appartient à un ministère (pour le filtrage multi-ministères).
     * referencedColumnName explicite : sans lui, JPA référence par défaut
     * la clé primaire (id_ministere, un UUID) au lieu du code métier utilisé
     * partout ailleurs (filtre Hibernate, SecurityUtils...).
     */
    @ManyToOne
    @JoinColumn(name = "code_ministere", referencedColumnName = "code_ministere")
    private Ministere ministere;

    /**
     * Un agent peut être responsable de plusieurs actions
     */
    @JsonIgnore
    @OneToMany(mappedBy = "responsable")
    private List<Action> actions;

    /**
     * Un agent peut avoir plusieurs affectations
     */
    @JsonIgnore
    @OneToMany(mappedBy = "agent")
    private List<Affectation> affectations;


    @ManyToOne
    @JoinColumn(name = "id_profil")
    private Profil profil;
    // ================= GETTERS / SETTERS =================

    public String getId() {
        return id;
    }

    public Agent setId(String id) {
        this.id = id;
        return this;
    }

    public String getMatricule() {
        return matricule;
    }

    public Agent setMatricule(String matricule) {
        this.matricule = matricule;
        return this;
    }

    public String getPassword() {
        return password;
    }

    public Agent setPassword(String password) {
        this.password = password;
        return this;
    }

    public Profil getProfil() {
        return profil;
    }

    public void setProfil(Profil profil) {
        this.profil = profil;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public Agent setEnabled(Boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public String getNpi() {
        return npi;
    }

    public Agent setNpi(String npi) {
        this.npi = npi;
        return this;
    }

    public String getNom() {
        return nom;
    }

    public Agent setNom(String nom) {
        this.nom = nom;
        return this;
    }

    public String getPrenoms() {
        return prenoms;
    }

    public Agent setPrenoms(String prenoms) {
        this.prenoms = prenoms;
        return this;
    }

    public Sexe getSexe() {
        return sexe;
    }

    public Agent setSexe(Sexe sexe) {
        this.sexe = sexe;
        return this;
    }

    public Role getRole() {
        return role;
    }

    public Agent setRole(Role role) {
        this.role = role;
        return this;
    }

    public LocalDate getDateNaissance() {
        return dateNaissance;
    }

    public Agent setDateNaissance(LocalDate dateNaissance) {
        this.dateNaissance = dateNaissance;
        return this;
    }

    public LocalDate getDatePriseService() {
        return datePriseService;
    }

    public Agent setDatePriseService(LocalDate datePriseService) {
        this.datePriseService = datePriseService;
        return this;
    }

    public UniteAdministrative getUnite() {
        return unite;
    }

    public Agent setUnite(UniteAdministrative unite) {
        this.unite = unite;
        return this;
    }

    public Ministere getMinistere() {
        return ministere;
    }

    public Agent setMinistere(Ministere ministere) {
        this.ministere = ministere;
        return this;
    }

    public List<Action> getActions() {
        return actions;
    }

    public Agent setActions(List<Action> actions) {
        this.actions = actions;
        return this;
    }

    public List<Affectation> getAffectations() {
        return affectations;
    }

    public Agent setAffectations(List<Affectation> affectations) {
        this.affectations = affectations;
        return this;
    }

    public String getEmail() {
        return email;
    }

    public Agent setEmail(String email) {
        this.email = email;
        return this;
    }

    public boolean isRevoque() { return Boolean.TRUE.equals(revoque); }
    public Agent setRevoque(Boolean revoque) { this.revoque = revoque; return this; }
    public java.time.LocalDateTime getDateStatut() { return dateStatut; }
    public Agent setDateStatut(java.time.LocalDateTime dateStatut) { this.dateStatut = dateStatut; return this; }
    public String getMotifStatut() { return motifStatut; }
    public Agent setMotifStatut(String motifStatut) { this.motifStatut = motifStatut; return this; }
}
