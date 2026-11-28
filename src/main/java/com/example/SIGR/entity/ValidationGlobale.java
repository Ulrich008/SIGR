package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.time.LocalDateTime;

/**
 * Bloc consolidé par le CCI (IGF 2.3) : tous les processus, risques,
 * évaluations et plans de mitigation des départements opérationnels d'un
 * ministère, une fois validés un à un. Le CCI le transmet au DG pour
 * validation globale ; le DG l'envoie ensuite au SGM, président du CMMR,
 * pour la validation finale.
 */
@Entity
@Table(name = "validation_globale")
@Audited
@FilterDef(name = "ministereFilter", parameters = @ParamDef(name = "codeMinistere", type = String.class))
@Filter(name = "ministereFilter", condition = "code_ministere = :codeMinistere")
public class ValidationGlobale extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_validation_globale", updatable = false, nullable = false)
    private String id;

    @Column(name = "code", length = 50, unique = true, nullable = false)
    private String code;

    @Column(name = "libelle", length = 200)
    private String libelle;

    @Column(name = "annee")
    private Integer annee;

    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @ManyToOne
    @JoinColumn(name = "code_ministere", referencedColumnName = "code_ministere", nullable = false)
    private Ministere ministere;

    @Enumerated(EnumType.STRING)
    @Column(name = "etape", length = 20, nullable = false)
    private EtapeBloc etape = EtapeBloc.CONSOLIDATION;

    @Enumerated(EnumType.STRING)
    @Column(name = "avis", length = 20)
    private AvisRisque avis;

    @Column(name = "motif", length = 1000)
    private String motif;

    @Column(name = "matricule_emetteur_avis", length = 50)
    private String matriculeEmetteurAvis;

    @Column(name = "date_derniere_etape")
    private LocalDateTime dateDerniereEtape;

    // Contenu du bloc au moment de sa transmission au DG
    @Column(name = "nb_processus")
    private Integer nbProcessus;

    @Column(name = "nb_risques")
    private Integer nbRisques;

    @Column(name = "nb_evaluations")
    private Integer nbEvaluations;

    @Column(name = "nb_plans")
    private Integer nbPlans;

    public String getId() { return id; }

    public String getCode() { return code; }
    public ValidationGlobale setCode(String code) { this.code = code; return this; }

    public String getLibelle() { return libelle; }
    public ValidationGlobale setLibelle(String libelle) { this.libelle = libelle; return this; }

    public Integer getAnnee() { return annee; }
    public ValidationGlobale setAnnee(Integer annee) { this.annee = annee; return this; }

    public Ministere getMinistere() { return ministere; }
    public ValidationGlobale setMinistere(Ministere ministere) { this.ministere = ministere; return this; }

    public EtapeBloc getEtape() { return etape; }
    public ValidationGlobale setEtape(EtapeBloc etape) {
        this.etape = etape;
        this.dateDerniereEtape = LocalDateTime.now();
        return this;
    }

    public AvisRisque getAvis() { return avis; }
    public ValidationGlobale setAvis(AvisRisque avis) { this.avis = avis; return this; }

    public String getMotif() { return motif; }
    public ValidationGlobale setMotif(String motif) { this.motif = motif; return this; }

    public String getMatriculeEmetteurAvis() { return matriculeEmetteurAvis; }
    public ValidationGlobale setMatriculeEmetteurAvis(String m) { this.matriculeEmetteurAvis = m; return this; }

    public LocalDateTime getDateDerniereEtape() { return dateDerniereEtape; }

    public Integer getNbProcessus() { return nbProcessus; }
    public Integer getNbRisques() { return nbRisques; }
    public Integer getNbEvaluations() { return nbEvaluations; }
    public Integer getNbPlans() { return nbPlans; }

    public ValidationGlobale setContenu(int processus, int risques, int evaluations, int plans) {
        this.nbProcessus = processus;
        this.nbRisques = risques;
        this.nbEvaluations = evaluations;
        this.nbPlans = plans;
        return this;
    }
}
