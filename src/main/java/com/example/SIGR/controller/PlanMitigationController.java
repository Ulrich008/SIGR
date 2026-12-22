package com.example.SIGR.controller;

import com.example.SIGR.dto.request.PlanMitigationRequest;
import com.example.SIGR.dto.response.PlanMitigationResponse;
import com.example.SIGR.services.PlanMitigationExportService;
import com.example.SIGR.services.PlanMitigationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;

import jakarta.validation.Valid;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/plans-mitigation")
@Tag(
        name = "Plan de Mitigation",
        description = "API de gestion des plans de mitigation (basée sur code métier)"
)
public class PlanMitigationController {

    private final PlanMitigationService service;
    private final PlanMitigationExportService exportService;

    public PlanMitigationController(PlanMitigationService service, PlanMitigationExportService exportService) {
        this.exportService = exportService;
        this.service = service;
    }

    // ================= CREATE =================
    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_ACTION', 'CMMR')")
    @PostMapping
    @Operation(
            summary = "Créer un plan de mitigation",
            description = "Le code est généré automatiquement",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            examples = @ExampleObject(
                                    name = "Création plan mitigation",
                                    value = """
                                    {
                                      "description": "Réduction du risque de fraude",
                                      "dateCreation": "2026-05-07",
                                      "codesRisques": ["RIS-001"]
                                    }
                                    """
                            )
                    )
            )
    )
    public ResponseEntity<PlanMitigationResponse> create(
            @Valid @RequestBody PlanMitigationRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(service.create(request));
    }

    // ================= GÉNÉRATION AUTOMATIQUE =================
    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_ACTION', 'CMMR')")
    @PostMapping("/generer")
    @Operation(summary = "Générer un plan à partir des processus, actions et indicateurs choisis")
    public ResponseEntity<PlanMitigationResponse> generer(
            @Valid @RequestBody com.example.SIGR.dto.request.GenerationPlanMitigationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.generer(null, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_ACTION', 'CMMR')")
    @PutMapping("/{code}/generer")
    @Operation(summary = "Régénérer un plan avec une nouvelle sélection")
    public ResponseEntity<PlanMitigationResponse> regenerer(
            @PathVariable String code,
            @Valid @RequestBody com.example.SIGR.dto.request.GenerationPlanMitigationRequest request
    ) {
        return ResponseEntity.ok(service.generer(code, request));
    }

    // ================= GET ALL =================
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    @Operation(
            summary = "Lister tous les plans de mitigation",
            description = "Retourne tous les plans de mitigation"
    )
    public ResponseEntity<List<PlanMitigationResponse>> getAll() {
        return ResponseEntity.ok(service.getAll());
    }

    // ================= GET BY CODE =================
    // ================= EXPORTS =================

    /** Tous les profils : plan de mitigation au format PDF */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}/export/pdf")
    @Operation(summary = "Exporter un plan de mitigation en PDF")
    public ResponseEntity<byte[]> exportPdf(@PathVariable String code) {
        return fichier(exportService.pdf(code), code, "pdf", MediaType.APPLICATION_PDF);
    }

    /** Tous les profils : plan de mitigation au format Excel */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}/export/excel")
    @Operation(summary = "Exporter un plan de mitigation en Excel")
    public ResponseEntity<byte[]> exportExcel(@PathVariable String code) {
        return fichier(exportService.excel(code), code, "xlsx",
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    private static ResponseEntity<byte[]> fichier(byte[] contenu, String code, String extension, MediaType type) {
        String nom = "Plan_mitigation_" + code.replaceAll("[^A-Za-z0-9_-]", "_") + "." + extension;
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nom, java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION)
                .body(contenu);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}")
    @Operation(
            summary = "Récupérer un plan de mitigation par code métier"
    )
    public ResponseEntity<PlanMitigationResponse> getByCode(
            @PathVariable String code
    ) {
        return ResponseEntity.ok(service.getByCode(code));
    }

    // ================= UPDATE =================
    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_ACTION', 'CMMR')")
    @PutMapping("/{code}")
    @Operation(
            summary = "Modifier un plan de mitigation par code métier",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            examples = @ExampleObject(
                                    name = "Modification plan mitigation",
                                    value = """
                                    {
                                      "description": "Mise à jour du plan",
                                      "dateCreation": "2026-05-07",
                                      "codesRisques": ["RIS-001"]
                                    }
                                    """
                            )
                    )
            )
    )
    public ResponseEntity<PlanMitigationResponse> update(
            @PathVariable String code,
            @Valid @RequestBody PlanMitigationRequest request
    ) {
        return ResponseEntity.ok(service.updateByCode(code, request));
    }

    // ================= CLÔTURE =================
    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI')")
    @PatchMapping("/{code}/cloturer")
    @Operation(
            summary = "Clôturer un plan de mitigation",
            description = "Réservé au CCI : confirme que le plan est terminé et le clôture définitivement."
    )
    public ResponseEntity<PlanMitigationResponse> cloturer(
            @PathVariable String code
    ) {
        return ResponseEntity.ok(service.cloturer(code));
    }

    // ================= DELETE =================
    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_ACTION')")
    @DeleteMapping("/{code}")
    @Operation(
            summary = "Supprimer un plan de mitigation par code métier"
    )
    public ResponseEntity<Void> delete(
            @PathVariable String code
    ) {
        service.deleteByCode(code);
        return ResponseEntity.noContent().build();
    }

    // ================= CIRCUIT DE VALIDATION (IGF 2.3) =================

    /** MANAGER_RISQUE : transmet un plan de mitigation au CCI pour pré-validation */
    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE')")
    @PatchMapping("/{code}/transmettre")
    @Operation(
            summary = "Transmettre un plan de mitigation au CCI pour pré-validation",
            description = "Circuit IGF 2.3 : Manager Risque -> CCI (pré-validation) -> Responsable Risque / DG (validation) -> Validé."
    )
    public ResponseEntity<PlanMitigationResponse> transmettre(@PathVariable String code) {
        return ResponseEntity.ok(service.transmettre(code));
    }

    /**
     * CCI (pré-validation) ou RESPONSABLE_RISQUES / DG (validation) :
     * Valider, Différer ou Rejeter (motif obligatoire pour les deux derniers).
     */
    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI', 'RESPONSABLE_RISQUES')")
    @PatchMapping("/{code}/avis")
    @Operation(
            summary = "Valider, différer ou rejeter un plan de mitigation",
            description = "Valider fait avancer (CCI -> DG -> Validé) ; différer ou rejeter renvoie en formulation chez le Manager Risque. Le CCI et le Manager Risque sont notifiés."
    )
    public ResponseEntity<PlanMitigationResponse> validerAvis(
            @PathVariable String code,
            @Valid @RequestBody com.example.SIGR.dto.request.AvisRisqueRequest request
    ) {
        return ResponseEntity.ok(service.validerAvis(code, request));
    }
}
