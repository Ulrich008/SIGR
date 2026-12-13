package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Partage d'une évaluation de risque avec une autre structure, qui prend en
 * charge une partie du risque (stratégie « Transférer (ou partager) », comme
 * un contrat d'assurance, une externalisation ou une sous-traitance).
 *
 * Pas de filtre ministère sur cette entité : la structure destinataire peut
 * appartenir à un autre ministère. Les droits de lecture sont vérifiés dans
 * PartageEvaluationService.
 */
@Entity
@Table(name = "partage_evaluation")
@Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
public class PartageEvaluation extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_partage", length = 50)
    private String id;

    @Column(name = "code", length = 50, unique = true, nullable = false)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_evaluation", nullable = false)
    private Evaluation evaluation;

    /** Structure qui partage (celle du processus du risque) */
    @ManyToOne
    @JoinColumn(name = "id_unite_origine", nullable = false)
    private UniteAdministrative uniteOrigine;

    /**
     * Structure du système qui prend en charge le risque. Nulle lorsque le
     * risque est transféré à une structure extérieure (structureExterne).
     */
    @ManyToOne
    @JoinColumn(name = "id_unite_destinataire")
    private UniteAdministrative uniteDestinataire;

    /** Structure hors du système (assureur, prestataire…), saisie librement */
    @Column(name = "structure_externe", length = 255)
    private String structureExterne;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_transfert", length = 20, nullable = false)
    private TypeTransfert typeTransfert = TypeTransfert.GLOBAL;

    /**
     * Transfert partiel : bonnes pratiques inexistantes de l'évaluation
     * transférées, une par ligne. Nul pour un transfert global.
     */
    @Column(name = "pratiques_transferees", columnDefinition = "TEXT")
    private String pratiquesTransferees;

    @Column(name = "echeance")
    private LocalDate echeance;

    @Column(name = "message", length = 1000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", length = 20, nullable = false)
    private StatutPartage statut = StatutPartage.EN_ATTENTE;

    @Column(name = "partage_par", length = 50, nullable = false)
    private String partagePar;

    @Column(name = "date_partage", nullable = false)
    private LocalDateTime datePartage;

    @Column(name = "repondu_par", length = 50)
    private String reponduPar;

    @Column(name = "date_reponse")
    private LocalDateTime dateReponse;

    @Column(name = "commentaire_reponse", length = 1000)
    private String commentaireReponse;

    public String getId() { return id; }
    public String getCode() { return code; }
    public PartageEvaluation setCode(String code) { this.code = code; return this; }
    public Evaluation getEvaluation() { return evaluation; }
    public PartageEvaluation setEvaluation(Evaluation evaluation) { this.evaluation = evaluation; return this; }
    public UniteAdministrative getUniteOrigine() { return uniteOrigine; }
    public PartageEvaluation setUniteOrigine(UniteAdministrative u) { this.uniteOrigine = u; return this; }
    public UniteAdministrative getUniteDestinataire() { return uniteDestinataire; }
    public PartageEvaluation setUniteDestinataire(UniteAdministrative u) { this.uniteDestinataire = u; return this; }
    public String getStructureExterne() { return structureExterne; }
    public PartageEvaluation setStructureExterne(String v) { this.structureExterne = v; return this; }
    public TypeTransfert getTypeTransfert() { return typeTransfert; }
    public PartageEvaluation setTypeTransfert(TypeTransfert v) { this.typeTransfert = v; return this; }
    public String getPratiquesTransferees() { return pratiquesTransferees; }
    public PartageEvaluation setPratiquesTransferees(String v) { this.pratiquesTransferees = v; return this; }

    /** Bonnes pratiques transférées, une par élément */
    public java.util.List<String> getPratiquesTransfereesList() {
        if (pratiquesTransferees == null || pratiquesTransferees.isBlank()) return java.util.List.of();
        return java.util.Arrays.stream(pratiquesTransferees.split("\\r?\\n"))
                .map(String::trim).filter(v -> !v.isEmpty()).toList();
    }

    /** Destinataire hors du système : pas de réponse attendue dans SIGR */
    public boolean isExterne() { return uniteDestinataire == null; }

    /** Nom du destinataire, qu'il soit une structure du système ou non */
    public String getLibelleDestinataire() {
        String nom = uniteDestinataire != null ? uniteDestinataire.getLibelle() : structureExterne;
        return nom == null ? null : nom.trim();
    }
    public LocalDate getEcheance() { return echeance; }
    public PartageEvaluation setEcheance(LocalDate v) { this.echeance = v; return this; }
    public String getMessage() { return message; }
    public PartageEvaluation setMessage(String v) { this.message = v; return this; }
    public StatutPartage getStatut() { return statut; }
    public PartageEvaluation setStatut(StatutPartage v) { this.statut = v; return this; }
    public String getPartagePar() { return partagePar; }
    public PartageEvaluation setPartagePar(String v) { this.partagePar = v; return this; }
    public LocalDateTime getDatePartage() { return datePartage; }
    public PartageEvaluation setDatePartage(LocalDateTime v) { this.datePartage = v; return this; }
    public String getReponduPar() { return reponduPar; }
    public PartageEvaluation setReponduPar(String v) { this.reponduPar = v; return this; }
    public LocalDateTime getDateReponse() { return dateReponse; }
    public PartageEvaluation setDateReponse(LocalDateTime v) { this.dateReponse = v; return this; }
    public String getCommentaireReponse() { return commentaireReponse; }
    public PartageEvaluation setCommentaireReponse(String v) { this.commentaireReponse = v; return this; }
}
