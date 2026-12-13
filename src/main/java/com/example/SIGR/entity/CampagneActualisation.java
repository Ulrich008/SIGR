package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Campagne semestrielle d'actualisation de la cartographie des risques
 * d'un ministère (observation INStaD n° 4). Lancée par le CMMR avec
 * la note du SGM comme élément déclencheur ; à la clôture, l'état de la
 * cartographie est figé (voir {@link CampagneVersionLigne}).
 */
@Entity
@Table(name = "campagne_actualisation",
        uniqueConstraints = @UniqueConstraint(columnNames = {"code_ministere", "annee", "semestre"}))
@FilterDef(name = "ministereFilter", parameters = @ParamDef(name = "codeMinistere", type = String.class))
@Filter(name = "ministereFilter", condition = "code_ministere = :codeMinistere")
public class CampagneActualisation extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_campagne", updatable = false, nullable = false)
    private String id;

    @Column(name = "code", length = 60, unique = true, nullable = false)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "code_ministere", referencedColumnName = "code_ministere", nullable = false)
    private Ministere ministere;

    @Column(name = "annee", nullable = false)
    private Integer annee;

    /** 1 (janvier-juin) ou 2 (juillet-décembre) */
    @Column(name = "semestre", nullable = false)
    private Integer semestre;

    @Column(name = "date_lancement", nullable = false)
    private LocalDate dateLancement;

    @Column(name = "date_limite", nullable = false)
    private LocalDate dateLimite;

    @Column(name = "instructions", length = 2000)
    private String instructions;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", length = 20, nullable = false)
    private StatutCampagne statut;

    // Note du SGM : métadonnées ici, contenu dans campagne_note
    @Column(name = "note_reference", length = 100)
    private String noteReference;

    @Column(name = "note_nom_fichier", length = 255, nullable = false)
    private String noteNomFichier;

    @Column(name = "note_type_mime", length = 150, nullable = false)
    private String noteTypeMime;

    @Column(name = "note_taille", nullable = false)
    private Long noteTaille;

    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true, optional = false)
    @JoinColumn(name = "id_note", nullable = false)
    private NoteCampagne note;

    @Column(name = "date_cloture")
    private LocalDateTime dateCloture;

    @Column(name = "cloture_par", length = 50)
    private String cloturePar;

    public String getId() { return id; }
    public String getCode() { return code; }
    public Ministere getMinistere() { return ministere; }
    public Integer getAnnee() { return annee; }
    public Integer getSemestre() { return semestre; }
    public LocalDate getDateLancement() { return dateLancement; }
    public LocalDate getDateLimite() { return dateLimite; }
    public String getInstructions() { return instructions; }
    public StatutCampagne getStatut() { return statut; }
    public String getNoteReference() { return noteReference; }
    public String getNoteNomFichier() { return noteNomFichier; }
    public String getNoteTypeMime() { return noteTypeMime; }
    public Long getNoteTaille() { return noteTaille; }
    public NoteCampagne getNote() { return note; }
    public LocalDateTime getDateCloture() { return dateCloture; }
    public String getCloturePar() { return cloturePar; }

    public String getLibelle() {
        return "Actualisation S" + semestre + " " + annee;
    }

    public CampagneActualisation setCode(String code) { this.code = code; return this; }
    public CampagneActualisation setMinistere(Ministere ministere) { this.ministere = ministere; return this; }
    public CampagneActualisation setAnnee(Integer annee) { this.annee = annee; return this; }
    public CampagneActualisation setSemestre(Integer semestre) { this.semestre = semestre; return this; }
    public CampagneActualisation setDateLancement(LocalDate d) { this.dateLancement = d; return this; }
    public CampagneActualisation setDateLimite(LocalDate d) { this.dateLimite = d; return this; }
    public CampagneActualisation setInstructions(String instructions) { this.instructions = instructions; return this; }
    public CampagneActualisation setStatut(StatutCampagne statut) { this.statut = statut; return this; }
    public CampagneActualisation setNoteReference(String v) { this.noteReference = v; return this; }
    public CampagneActualisation setNoteNomFichier(String v) { this.noteNomFichier = v; return this; }
    public CampagneActualisation setNoteTypeMime(String v) { this.noteTypeMime = v; return this; }
    public CampagneActualisation setNoteTaille(Long v) { this.noteTaille = v; return this; }
    public CampagneActualisation setNote(NoteCampagne note) { this.note = note; return this; }
    public CampagneActualisation setDateCloture(LocalDateTime d) { this.dateCloture = d; return this; }
    public CampagneActualisation setCloturePar(String v) { this.cloturePar = v; return this; }
}
