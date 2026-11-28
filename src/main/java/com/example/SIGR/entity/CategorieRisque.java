package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

/**
 * DGI (menu Formulation) : catégorie de risques paramétrable, par exemple
 * « Risques d'incivisme fiscal » à la DGI. Une catégorie sans ministère est
 * commune à toutes les administrations ; sinon elle est propre au
 * ministère indiqué. Le suivi de chaque famille peut être confié à une
 * structure compétente (uniteSuivi).
 */
@Entity
@Table(name = "categorie_risque")
@Audited
public class CategorieRisque extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_categorie", updatable = false, nullable = false)
    private String id;

    @Column(name = "code", length = 50, unique = true, nullable = false)
    private String code;

    @Column(name = "libelle", length = 200, nullable = false)
    private String libelle;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "actif", nullable = false)
    private Boolean actif = true;

    /** null = catégorie commune à tous les ministères */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "code_ministere", referencedColumnName = "code_ministere")
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    private Ministere ministere;

    /** Structure chargée du suivi de cette famille de risques */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_unite_suivi")
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    private UniteAdministrative uniteSuivi;

    public String getId() { return id; }
    public String getCode() { return code; }
    public CategorieRisque setCode(String code) { this.code = code; return this; }
    public String getLibelle() { return libelle; }
    public CategorieRisque setLibelle(String libelle) { this.libelle = libelle; return this; }
    public String getDescription() { return description; }
    public CategorieRisque setDescription(String description) { this.description = description; return this; }
    public Boolean getActif() { return actif == null || actif; }
    public CategorieRisque setActif(Boolean actif) { this.actif = actif; return this; }
    public Ministere getMinistere() { return ministere; }
    public CategorieRisque setMinistere(Ministere ministere) { this.ministere = ministere; return this; }
    public UniteAdministrative getUniteSuivi() { return uniteSuivi; }
    public CategorieRisque setUniteSuivi(UniteAdministrative uniteSuivi) { this.uniteSuivi = uniteSuivi; return this; }
}
