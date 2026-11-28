package com.example.SIGR.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.time.LocalDateTime;

/**
 * État d'un élément dans le circuit de validation (observation IGF 2.3) :
 * processus, évaluation et plan de mitigation (actions + indicateurs)
 * suivent le même circuit que les risques :
 *
 *   Manager Risque (FORMALISATION) -[transmet]-> CCI (pré-validation)
 *   -[valide]-> Responsable Risque = DG (validation) -[valide]-> VALIDEE
 *
 * Différer ou Rejeter (CCI ou DG, motif obligatoire) ramène l'élément en
 * FORMALISATION chez le Manager Risque.
 *
 * Le risque garde ses propres colonnes historiques (etape_validation,
 * avis_risque, motif...) : cet embeddable est réservé aux autres éléments.
 */
@Embeddable
public class EtatValidation {

    @Enumerated(EnumType.STRING)
    @Column(name = "etape_validation", length = 30)
    private EtapeValidation etape = EtapeValidation.FORMALISATION;

    @Enumerated(EnumType.STRING)
    @Column(name = "avis_validation", length = 20)
    private AvisRisque avis;

    @Column(name = "motif_validation", length = 1000)
    private String motif;

    /** Matricule de l'agent qui a rendu le dernier avis */
    @Column(name = "matricule_emetteur_avis", length = 50)
    private String matriculeEmetteurAvis;

    @Column(name = "date_derniere_etape")
    private LocalDateTime dateDerniereEtape;

    /** Une ligne antérieure au circuit (colonne NULL) est en formulation */
    public EtapeValidation getEtape() {
        return etape != null ? etape : EtapeValidation.FORMALISATION;
    }

    public EtatValidation setEtape(EtapeValidation etape) {
        this.etape = etape;
        this.dateDerniereEtape = LocalDateTime.now();
        return this;
    }

    public boolean estEnCoursDeValidation() {
        EtapeValidation e = getEtape();
        return e == EtapeValidation.CCI || e == EtapeValidation.RESPONSABLE;
    }

    public boolean estValide() {
        return getEtape() == EtapeValidation.VALIDEE;
    }

    public AvisRisque getAvis() { return avis; }
    public EtatValidation setAvis(AvisRisque avis) { this.avis = avis; return this; }

    public String getMotif() { return motif; }
    public EtatValidation setMotif(String motif) { this.motif = motif; return this; }

    public String getMatriculeEmetteurAvis() { return matriculeEmetteurAvis; }
    public EtatValidation setMatriculeEmetteurAvis(String m) { this.matriculeEmetteurAvis = m; return this; }

    public LocalDateTime getDateDerniereEtape() { return dateDerniereEtape; }
}
