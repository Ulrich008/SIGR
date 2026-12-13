package com.example.SIGR.dto.request;

import com.example.SIGR.entity.PrioriteRecommandation;
import com.example.SIGR.entity.SourceRecommandation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Saisie ou import d'une recommandation externe (INStaD n° 9) */
public class RecommandationExterneRequest {

    @NotNull(message = "La source de la recommandation est obligatoire")
    private SourceRecommandation source;

    @Size(max = 100, message = "La référence ne doit pas dépasser 100 caractères")
    private String reference;

    @NotBlank(message = "La mission ou le rapport d'origine est obligatoire")
    @Size(max = 500, message = "La mission ne doit pas dépasser 500 caractères")
    private String mission;

    private LocalDate dateRapport;

    @Size(max = 2000, message = "Le constat ne doit pas dépasser 2000 caractères")
    private String constat;

    @NotBlank(message = "La recommandation est obligatoire")
    @Size(max = 2000, message = "La recommandation ne doit pas dépasser 2000 caractères")
    private String recommandation;

    @NotNull(message = "La priorité est obligatoire")
    private PrioriteRecommandation priorite;

    @NotBlank(message = "La structure chargée de la mise en œuvre est obligatoire")
    private String codeUnite;

    @Size(max = 200, message = "Le responsable ne doit pas dépasser 200 caractères")
    private String responsable;

    private LocalDate echeance;

    public SourceRecommandation getSource() { return source; }
    public RecommandationExterneRequest setSource(SourceRecommandation v) { this.source = v; return this; }
    public String getReference() { return reference; }
    public RecommandationExterneRequest setReference(String v) { this.reference = v; return this; }
    public String getMission() { return mission; }
    public RecommandationExterneRequest setMission(String v) { this.mission = v; return this; }
    public LocalDate getDateRapport() { return dateRapport; }
    public RecommandationExterneRequest setDateRapport(LocalDate v) { this.dateRapport = v; return this; }
    public String getConstat() { return constat; }
    public RecommandationExterneRequest setConstat(String v) { this.constat = v; return this; }
    public String getRecommandation() { return recommandation; }
    public RecommandationExterneRequest setRecommandation(String v) { this.recommandation = v; return this; }
    public PrioriteRecommandation getPriorite() { return priorite; }
    public RecommandationExterneRequest setPriorite(PrioriteRecommandation v) { this.priorite = v; return this; }
    public String getCodeUnite() { return codeUnite; }
    public RecommandationExterneRequest setCodeUnite(String v) { this.codeUnite = v; return this; }
    public String getResponsable() { return responsable; }
    public RecommandationExterneRequest setResponsable(String v) { this.responsable = v; return this; }
    public LocalDate getEcheance() { return echeance; }
    public RecommandationExterneRequest setEcheance(LocalDate v) { this.echeance = v; return this; }
}
