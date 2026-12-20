package com.example.SIGR.entity;

import com.example.SIGR.entity.audit.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.time.LocalDate;
import java.util.List;

@Entity
@Table(name = "action")
@Audited
@FilterDef(name = "ministereFilter", parameters = @ParamDef(name = "codeMinistere", type = String.class))
@Filter(name = "ministereFilter", condition = "(code_risque IN (SELECT r.code FROM risque r WHERE r.code_processus IN (SELECT p.code_processus FROM processus p WHERE p.id_unite IN (SELECT ua.id_unite FROM unite_administrative ua WHERE ua.code_ministere = :codeMinistere))) OR id_plan IN (SELECT pmr.id_plan FROM plan_mitigation_risque pmr JOIN risque r ON r.id_risque = pmr.id_risque WHERE r.code_processus IN (SELECT p.code_processus FROM processus p WHERE p.id_unite IN (SELECT ua.id_unite FROM unite_administrative ua WHERE ua.code_ministere = :codeMinistere))))")
@FilterDef(name = "uaFilter", parameters = @ParamDef(name = "codeUnite", type = String.class))
@Filter(name = "uaFilter", condition = "(code_risque IN (SELECT r.code FROM risque r WHERE r.code_processus IN (SELECT p.code_processus FROM processus p WHERE p.id_unite IN (SELECT ua.id_unite FROM unite_administrative ua WHERE ua.code_unite = :codeUnite))) OR id_plan IN (SELECT pmr.id_plan FROM plan_mitigation_risque pmr JOIN risque r ON r.id_risque = pmr.id_risque WHERE r.code_processus IN (SELECT p.code_processus FROM processus p WHERE p.id_unite IN (SELECT ua.id_unite FROM unite_administrative ua WHERE ua.code_unite = :codeUnite))))")
public class Action extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_action", length = 50)
    private String id;

    @Column(name = "code_action", length = 50, unique = true, nullable = false)
    private String code;

    @Column(name = "libelle", length = 2000)
    private String libelle;

    @Column(name = "code_risque", length = 50)
    private String codeRisque;

    @Column(name = "bonne_pratique", length = 500)
    private String bonnePratique;

    /**
     * Date de début de l'action
     */
    @Column(name = "date_debut")
    private LocalDate dateDebut;

    /**
     * Date de fin prévue de l'action
     */
    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", length = 50, nullable = false)
    private StatutAction statut;

    /**
     * Budget prévu pour la mise en œuvre de l'action, en FCFA (IGF 1.5).
     * Une action dont le coût est > 0 est dite « à incidence financière ».
     */
    @Column(name = "cout_estimatif", precision = 18, scale = 2)
    private java.math.BigDecimal coutEstimatif;

    /** Code budgétaire de l'action (colonne « Code budgétaire » du PTAR) */
    @Column(name = "code_budget", length = 100)
    private String codeBudget;

    /** Rubrique « Coût » (INStaD n° 6) : origine des fonds (budget national, PTF...) */
    @Column(name = "source_financement", length = 255)
    private String sourceFinancement;

    /** Rubrique « Coût » (INStaD n° 6) : imputation budgétaire */
    @Column(name = "ligne_budgetaire", length = 255)
    private String ligneBudgetaire;

    /**
     * Indique si le budget de l'action a été inscrit au Plan de Travail
     * Annuel (PTAR). Tant qu'une action à incidence financière n'est pas
     * inscrite au PTAR, une alerte est levée (IGF 1.5).
     */
    @Column(name = "inscrit_pta")
    private Boolean inscritPta = false;

    // ===================== PROGRAMMATION PTAR =====================

    /**
     * Poids de l'action (en %) parmi les actions du même risque, en mode
     * PONDERE (voir Risque.modePoidsActions) : la somme des poids des
     * actions du risque vaut 100. Nul en mode LINEAIRE (poids = 100 / n).
     */
    @Column(name = "poids")
    private Integer poids;

    /** Taux d'exécution prévus (en %) pour chaque trimestre ; leur somme ne dépasse pas 100 */
    @Column(name = "taux_prevu_t1")
    private Integer tauxPrevuT1;

    @Column(name = "taux_prevu_t2")
    private Integer tauxPrevuT2;

    @Column(name = "taux_prevu_t3")
    private Integer tauxPrevuT3;

    @Column(name = "taux_prevu_t4")
    private Integer tauxPrevuT4;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode_execution", length = 20)
    private ModeExecution modeExecution;

    /** Valeur réalisée (en %), saisie selon l'avancement de l'action */
    @Column(name = "valeur_realisee")
    private Integer valeurRealisee;

    /** Explication des écarts entre le prévu et le réalisé (colonne du PTAR) */
    @Column(name = "commentaire_ecart", length = 1000)
    private String commentaireEcart;

    /**
     * RELATION :
     * Plusieurs actions peuvent appartenir à un même plan de mitigation
     * => Many Actions → One PlanMitigation
     */
    @ManyToOne
    // Facultatif : l'action est créée seule, puis regroupée dans un plan
    // généré automatiquement (voir PlanMitigationService.generer).
    @JoinColumn(name = "id_plan")
    private PlanMitigation planMitigation;

    /**
     * RELATION :
     * Plusieurs actions peuvent être assignées à un même agent responsable
     * => Many Actions → One Agent
     */
    @ManyToOne
    @JoinColumn(name = "matricule_responsable", referencedColumnName = "matricule_agent", nullable = false)
    private Agent responsable;

    // ===================== GETTERS / SETTERS =====================

    public String getId() {
        return id;
    }

    public Action setId(String id) {
        this.id = id;
        return this;
    }

    public String getCode() {
        return code;
    }

    public Action setCode(String code) {
        this.code = code;
        return this;
    }

    public String getLibelle() {
        return libelle;
    }

    public Action setLibelle(String libelle) {
        this.libelle = libelle;
        return this;
    }

    // Helpers pour convertir entre String (stockage) et List<String> (API)
    public List<String> getLibelles() {
        if (libelle == null || libelle.isEmpty()) {
            return new java.util.ArrayList<>();
        }
        return java.util.Arrays.asList(libelle.split(";")).stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(java.util.stream.Collectors.toList());
    }

    public Action setLibelles(List<String> libelles) {
        if (libelles == null || libelles.isEmpty()) {
            this.libelle = null;
        } else {
            this.libelle = String.join("; ", libelles);
        }
        return this;
    }

    public String getCodeRisque() {
        return codeRisque;
    }

    public Action setCodeRisque(String codeRisque) {
        this.codeRisque = codeRisque;
        return this;
    }

    public String getBonnePratique() {
        return bonnePratique;
    }

    public Action setBonnePratique(String bonnePratique) {
        this.bonnePratique = bonnePratique;
        return this;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public Action setDateDebut(LocalDate dateDebut) {
        this.dateDebut = dateDebut;
        return this;
    }

    public LocalDate getDateFin() {
        return dateFin;
    }

    public Action setDateFin(LocalDate dateFin) {
        this.dateFin = dateFin;
        return this;
    }

    public StatutAction getStatut() {
        return statut;
    }

    public Action setStatut(StatutAction statut) {
        this.statut = statut;
        return this;
    }

    public PlanMitigation getPlanMitigation() {
        return planMitigation;
    }

    public Action setPlanMitigation(PlanMitigation planMitigation) {
        this.planMitigation = planMitigation;
        return this;
    }

    public Agent getResponsable() {
        return responsable;
    }

    public Action setResponsable(Agent responsable) {
        this.responsable = responsable;
        return this;
    }

    public java.math.BigDecimal getCoutEstimatif() {
        return coutEstimatif;
    }

    public Action setCoutEstimatif(java.math.BigDecimal coutEstimatif) {
        this.coutEstimatif = coutEstimatif;
        return this;
    }

    public String getSourceFinancement() {
        return sourceFinancement;
    }

    public Action setSourceFinancement(String sourceFinancement) {
        this.sourceFinancement = sourceFinancement;
        return this;
    }

    public String getLigneBudgetaire() {
        return ligneBudgetaire;
    }

    public Action setLigneBudgetaire(String ligneBudgetaire) {
        this.ligneBudgetaire = ligneBudgetaire;
        return this;
    }

    public Boolean getInscritPta() {
        return Boolean.TRUE.equals(inscritPta);
    }

    public Action setInscritPta(Boolean inscritPta) {
        this.inscritPta = Boolean.TRUE.equals(inscritPta);
        return this;
    }

    /** Action à incidence financière : coût estimatif renseigné et > 0 */
    @Transient
    public boolean isIncidenceFinanciere() {
        return coutEstimatif != null && coutEstimatif.signum() > 0;
    }

    // ===================== PROGRAMMATION PTAR =====================

    public String getCodeBudget() { return codeBudget; }
    public Action setCodeBudget(String codeBudget) { this.codeBudget = codeBudget; return this; }

    public Integer getPoids() { return poids; }
    public Action setPoids(Integer poids) { this.poids = poids; return this; }
    public Integer getTauxPrevuT1() { return tauxPrevuT1; }
    public Action setTauxPrevuT1(Integer v) { this.tauxPrevuT1 = v; return this; }
    public Integer getTauxPrevuT2() { return tauxPrevuT2; }
    public Action setTauxPrevuT2(Integer v) { this.tauxPrevuT2 = v; return this; }
    public Integer getTauxPrevuT3() { return tauxPrevuT3; }
    public Action setTauxPrevuT3(Integer v) { this.tauxPrevuT3 = v; return this; }
    public Integer getTauxPrevuT4() { return tauxPrevuT4; }
    public Action setTauxPrevuT4(Integer v) { this.tauxPrevuT4 = v; return this; }
    public ModeExecution getModeExecution() { return modeExecution; }
    public Action setModeExecution(ModeExecution v) { this.modeExecution = v; return this; }
    public Integer getValeurRealisee() { return valeurRealisee; }
    public Action setValeurRealisee(Integer v) { this.valeurRealisee = v; return this; }
    public String getCommentaireEcart() { return commentaireEcart; }
    public Action setCommentaireEcart(String v) { this.commentaireEcart = v; return this; }

    /** Valeur physique prévue : somme des taux prévus des quatre trimestres */
    public int getValeurPrevue() {
        return java.util.stream.Stream.of(tauxPrevuT1, tauxPrevuT2, tauxPrevuT3, tauxPrevuT4)
                .filter(java.util.Objects::nonNull).mapToInt(Integer::intValue).sum();
    }

    /**
     * Performance Physique Globale : valeur réalisée / valeur physique
     * prévue, arrondie au centième et plafonnée à 1 (objectif atteint).
     * Nulle tant qu'aucun taux n'est prévu. Une valeur réalisée non saisie
     * compte pour 0.
     */
    public Double getPpg() {
        int prevue = getValeurPrevue();
        if (prevue <= 0) return null;
        int realisee = valeurRealisee != null ? valeurRealisee : 0;
        return Math.min(1.0, Math.round(realisee * 100.0 / prevue) / 100.0);
    }

    /** Atteint (PPG = 1), sinon non atteint si la date de fin est passée, sinon en cours */
    public EtatPerformance getEtatPerformance() {
        Double ppg = getPpg();
        if (ppg == null) return null;
        if (ppg >= 1) return EtatPerformance.ATTEINT;
        return dateFin != null && dateFin.isBefore(LocalDate.now())
                ? EtatPerformance.NON_ATTEINT
                : EtatPerformance.EN_COURS;
    }
}
