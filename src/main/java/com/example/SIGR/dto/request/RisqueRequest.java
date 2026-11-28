package com.example.SIGR.dto.request;

import com.example.SIGR.entity.AvisRisque;
import com.example.SIGR.entity.StrategieRisque;
import com.example.SIGR.entity.TypeRisque;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

public class RisqueRequest {

    @Size(max = 50, message = "Le code ne doit pas dépasser 50 caractères")
    private String code;

    @NotBlank(message = "Le libellé est obligatoire")
    @Size(max = 200, message = "Le libellé ne doit pas dépasser 200 caractères")
    private String libelle;

    /** Ancien champ (une seule finalité), conservé pour compatibilité ; préférer finalites */
    @Size(max = 2000, message = "La finalité ne doit pas dépasser 2000 caractères")
    private String finalite;

    /** DGI : finalités du processus menacées par ce risque (au moins une) */
    private List<String> finalites;

    /** DGI : description de la nature du risque */
    @Size(max = 5000, message = "La description ne doit pas dépasser 5000 caractères")
    private String description;

    /** DGI : facteurs déclencheurs */
    private List<String> facteursDeclencheurs;

    /** DGI : catégorie de risques (référentiel paramétrable) */
    private String codeCategorie;

    private List<String> causeProbable;

    private List<String> consequenceProbable;

    private List<String> bonnesPratiques;

    /** LINEAIRE (défaut) ou PONDERE — IGF 1.2 */
    private com.example.SIGR.entity.ModeCalculMaitrise modeCalculMaitrise;

    /** Poids (%) par bonne pratique préfixée, requis en mode PONDERE */
    private java.util.Map<String, Integer> poidsBonnesPratiques;

    private StrategieRisque strategieRisque;

    @NotNull(message = "La date d'identification est obligatoire")
    private LocalDate dateIdentification;

    @NotBlank(message = "Le code processus est obligatoire")
    private String codeProcessus;

    // 🔥 RENOMMÉ ICI
    private String codeCartographie;

    /** Ancien type figé, conservé pour compatibilité ; préférer codeCategorie */
    private TypeRisque typeRisque;

    private AvisRisque avis;

    @Size(max = 1000, message = "Le motif ne doit pas dépasser 1000 caractères")
    private String motif;

    private Boolean transmis = false;

    // ================= GETTERS / SETTERS =================

    public String getCode() {
        return code;
    }

    public RisqueRequest setCode(String code) {
        this.code = code;
        return this;
    }

    public String getLibelle() {
        return libelle;
    }

    public RisqueRequest setLibelle(String libelle) {
        this.libelle = libelle;
        return this;
    }

    public String getFinalite() {
        return finalite;
    }

    public RisqueRequest setFinalite(String finalite) {
        this.finalite = finalite;
        return this;
    }

    public List<String> getCauseProbable() {
        return causeProbable;
    }

    public RisqueRequest setCauseProbable(List<String> causeProbable) {
        this.causeProbable = causeProbable;
        return this;
    }

    public List<String> getConsequenceProbable() {
        return consequenceProbable;
    }

    public RisqueRequest setConsequenceProbable(List<String> consequenceProbable) {
        this.consequenceProbable = consequenceProbable;
        return this;
    }

    public List<String> getBonnesPratiques() {
        return bonnesPratiques;
    }

    public RisqueRequest setBonnesPratiques(List<String> bonnesPratiques) {
        this.bonnesPratiques = bonnesPratiques;
        return this;
    }

    public StrategieRisque getStrategieRisque() {
        return strategieRisque;
    }

    public RisqueRequest setStrategieRisque(StrategieRisque strategieRisque) {
        this.strategieRisque = strategieRisque;
        return this;
    }

    public LocalDate getDateIdentification() {
        return dateIdentification;
    }

    public RisqueRequest setDateIdentification(LocalDate dateIdentification) {
        this.dateIdentification = dateIdentification;
        return this;
    }

    public String getCodeProcessus() {
        return codeProcessus;
    }

    public RisqueRequest setCodeProcessus(String codeProcessus) {
        this.codeProcessus = codeProcessus;
        return this;
    }

    // 🔥 GETTER CORRIGÉ
    public String getCodeCartographie() {
        return codeCartographie;
    }

    public RisqueRequest setCodeCartographie(String codeCartographie) {
        this.codeCartographie = codeCartographie;
        return this;
    }

    public TypeRisque getTypeRisque() {
        return typeRisque;
    }

    public RisqueRequest setTypeRisque(TypeRisque typeRisque) {
        this.typeRisque = typeRisque;
        return this;
    }

    public AvisRisque getAvis() {
        return avis;
    }

    public RisqueRequest setAvis(AvisRisque avis) {
        this.avis = avis;
        return this;
    }

    public String getMotif() {
        return motif;
    }

    public RisqueRequest setMotif(String motif) {
        this.motif = motif;
        return this;
    }

    public Boolean getTransmis() {
        return transmis;
    }

    public RisqueRequest setTransmis(Boolean transmis) {
        this.transmis = transmis;
        return this;
    }

    public com.example.SIGR.entity.ModeCalculMaitrise getModeCalculMaitrise() {
        return modeCalculMaitrise;
    }

    public RisqueRequest setModeCalculMaitrise(com.example.SIGR.entity.ModeCalculMaitrise modeCalculMaitrise) {
        this.modeCalculMaitrise = modeCalculMaitrise;
        return this;
    }

    public java.util.Map<String, Integer> getPoidsBonnesPratiques() {
        return poidsBonnesPratiques;
    }

    public RisqueRequest setPoidsBonnesPratiques(java.util.Map<String, Integer> poidsBonnesPratiques) {
        this.poidsBonnesPratiques = poidsBonnesPratiques;
        return this;
    }

    // ================= DGI =================

    /** Finalités demandées : la liste si fournie, sinon l'ancien champ unique */
    public List<String> getFinalitesEffectives() {
        if (finalites != null && finalites.stream().anyMatch(f -> f != null && !f.isBlank())) {
            return finalites.stream().filter(f -> f != null && !f.isBlank()).map(String::trim).distinct().toList();
        }
        if (finalite != null && !finalite.isBlank()) {
            return java.util.Arrays.stream(finalite.split(";")).map(String::trim).filter(f -> !f.isEmpty()).toList();
        }
        return List.of();
    }

    public List<String> getFinalites() { return finalites; }
    public RisqueRequest setFinalites(List<String> finalites) { this.finalites = finalites; return this; }
    public String getDescription() { return description; }
    public RisqueRequest setDescription(String description) { this.description = description; return this; }
    public List<String> getFacteursDeclencheurs() { return facteursDeclencheurs; }
    public RisqueRequest setFacteursDeclencheurs(List<String> f) { this.facteursDeclencheurs = f; return this; }
    public String getCodeCategorie() { return codeCategorie; }
    public RisqueRequest setCodeCategorie(String codeCategorie) { this.codeCategorie = codeCategorie; return this; }
}
