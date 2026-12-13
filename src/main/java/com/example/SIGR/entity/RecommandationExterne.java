package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.time.LocalDate;

/**
 * Recommandation issue d'un autre périmètre (audit externe, IGFR, IGF,
 * Cour des comptes, PTF), importée ou saisie dans le SIGR pour un suivi
 * global et consolidé des recommandations de la structure (INStaD n° 9).
 */
@Entity
@Table(name = "recommandation_externe")
@Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
@FilterDef(name = "ministereFilter", parameters = @ParamDef(name = "codeMinistere", type = String.class))
@Filter(name = "ministereFilter", condition = "id_unite IN (SELECT ua.id_unite FROM unite_administrative ua WHERE ua.code_ministere = :codeMinistere)")
public class RecommandationExterne extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_recommandation_externe", length = 50)
    private String id;

    @Column(name = "code", length = 50, unique = true, nullable = false)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 30, nullable = false)
    private SourceRecommandation source;

    /** Numéro de la recommandation dans le rapport d'origine */
    @Column(name = "reference", length = 100)
    private String reference;

    /** Mission ou rapport d'origine */
    @Column(name = "mission", length = 500, nullable = false)
    private String mission;

    @Column(name = "date_rapport")
    private LocalDate dateRapport;

    @Column(name = "constat", length = 2000)
    private String constat;

    @Column(name = "recommandation", length = 2000, nullable = false)
    private String recommandation;

    @Enumerated(EnumType.STRING)
    @Column(name = "priorite", length = 20, nullable = false)
    private PrioriteRecommandation priorite;

    /** Structure chargée de la mise en œuvre */
    @ManyToOne
    @JoinColumn(name = "id_unite", nullable = false)
    private UniteAdministrative unite;

    /** Responsable de la mise en œuvre (nom ou fonction) */
    @Column(name = "responsable", length = 200)
    private String responsable;

    @Column(name = "echeance")
    private LocalDate echeance;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut_suivi", length = 30, nullable = false)
    private StatutSuiviRecommandation statutSuivi = StatutSuiviRecommandation.NON_ENTAME;

    @Column(name = "commentaire_suivi", length = 1000)
    private String commentaireSuivi;

    @Column(name = "date_suivi")
    private LocalDate dateSuivi;

    public String getId() { return id; }

    public String getCode() { return code; }
    public RecommandationExterne setCode(String code) { this.code = code; return this; }

    public SourceRecommandation getSource() { return source; }
    public RecommandationExterne setSource(SourceRecommandation source) { this.source = source; return this; }

    public String getReference() { return reference; }
    public RecommandationExterne setReference(String reference) { this.reference = reference; return this; }

    public String getMission() { return mission; }
    public RecommandationExterne setMission(String mission) { this.mission = mission; return this; }

    public LocalDate getDateRapport() { return dateRapport; }
    public RecommandationExterne setDateRapport(LocalDate dateRapport) { this.dateRapport = dateRapport; return this; }

    public String getConstat() { return constat; }
    public RecommandationExterne setConstat(String constat) { this.constat = constat; return this; }

    public String getRecommandation() { return recommandation; }
    public RecommandationExterne setRecommandation(String recommandation) { this.recommandation = recommandation; return this; }

    public PrioriteRecommandation getPriorite() { return priorite; }
    public RecommandationExterne setPriorite(PrioriteRecommandation priorite) { this.priorite = priorite; return this; }

    public UniteAdministrative getUnite() { return unite; }
    public RecommandationExterne setUnite(UniteAdministrative unite) { this.unite = unite; return this; }

    public String getResponsable() { return responsable; }
    public RecommandationExterne setResponsable(String responsable) { this.responsable = responsable; return this; }

    public LocalDate getEcheance() { return echeance; }
    public RecommandationExterne setEcheance(LocalDate echeance) { this.echeance = echeance; return this; }

    public StatutSuiviRecommandation getStatutSuivi() { return statutSuivi; }
    public RecommandationExterne setStatutSuivi(StatutSuiviRecommandation statutSuivi) { this.statutSuivi = statutSuivi; return this; }

    public String getCommentaireSuivi() { return commentaireSuivi; }
    public RecommandationExterne setCommentaireSuivi(String commentaireSuivi) { this.commentaireSuivi = commentaireSuivi; return this; }

    public LocalDate getDateSuivi() { return dateSuivi; }
    public RecommandationExterne setDateSuivi(LocalDate dateSuivi) { this.dateSuivi = dateSuivi; return this; }
}
