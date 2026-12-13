package com.example.SIGR.entity;

import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * Version figée de la cartographie à la clôture d'une campagne : une ligne
 * par risque, telle qu'elle était à cette date (historique des versions).
 */
@Entity
@Table(name = "campagne_version_ligne")
public class CampagneVersionLigne {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_ligne", updatable = false, nullable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_campagne", nullable = false)
    private CampagneActualisation campagne;

    @Column(name = "ordre", nullable = false)
    private Integer ordre;

    @Column(name = "code_risque", length = 50, nullable = false)
    private String codeRisque;

    @Column(name = "libelle_risque", length = 500)
    private String libelleRisque;

    @Column(name = "code_processus", length = 50)
    private String codeProcessus;

    @Column(name = "libelle_processus", length = 500)
    private String libelleProcessus;

    @Column(name = "code_unite", length = 50)
    private String codeUnite;

    @Column(name = "libelle_unite", length = 255)
    private String libelleUnite;

    @Column(name = "proprietaire", length = 255)
    private String proprietaire;

    @Column(name = "date_evaluation")
    private LocalDate dateEvaluation;

    @Column(name = "score_inherent")
    private Integer scoreInherent;

    @Column(name = "score_residuel")
    private Integer scoreResiduel;

    @Column(name = "criticite", length = 30)
    private String criticite;

    @Column(name = "actualise", nullable = false)
    private Boolean actualise;

    public CampagneActualisation getCampagne() { return campagne; }
    public Integer getOrdre() { return ordre; }
    public String getCodeRisque() { return codeRisque; }
    public String getLibelleRisque() { return libelleRisque; }
    public String getCodeProcessus() { return codeProcessus; }
    public String getLibelleProcessus() { return libelleProcessus; }
    public String getCodeUnite() { return codeUnite; }
    public String getLibelleUnite() { return libelleUnite; }
    public String getProprietaire() { return proprietaire; }
    public LocalDate getDateEvaluation() { return dateEvaluation; }
    public Integer getScoreInherent() { return scoreInherent; }
    public Integer getScoreResiduel() { return scoreResiduel; }
    public String getCriticite() { return criticite; }
    public Boolean getActualise() { return actualise; }

    public CampagneVersionLigne setCampagne(CampagneActualisation c) { this.campagne = c; return this; }
    public CampagneVersionLigne setOrdre(Integer v) { this.ordre = v; return this; }
    public CampagneVersionLigne setCodeRisque(String v) { this.codeRisque = v; return this; }
    public CampagneVersionLigne setLibelleRisque(String v) { this.libelleRisque = v; return this; }
    public CampagneVersionLigne setCodeProcessus(String v) { this.codeProcessus = v; return this; }
    public CampagneVersionLigne setLibelleProcessus(String v) { this.libelleProcessus = v; return this; }
    public CampagneVersionLigne setCodeUnite(String v) { this.codeUnite = v; return this; }
    public CampagneVersionLigne setLibelleUnite(String v) { this.libelleUnite = v; return this; }
    public CampagneVersionLigne setProprietaire(String v) { this.proprietaire = v; return this; }
    public CampagneVersionLigne setDateEvaluation(LocalDate v) { this.dateEvaluation = v; return this; }
    public CampagneVersionLigne setScoreInherent(Integer v) { this.scoreInherent = v; return this; }
    public CampagneVersionLigne setScoreResiduel(Integer v) { this.scoreResiduel = v; return this; }
    public CampagneVersionLigne setCriticite(String v) { this.criticite = v; return this; }
    public CampagneVersionLigne setActualise(Boolean v) { this.actualise = v; return this; }
}
