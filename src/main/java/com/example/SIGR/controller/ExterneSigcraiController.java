package com.example.SIGR.controller;

import com.example.SIGR.dto.response.externe.PlanAuditExterne;
import com.example.SIGR.dto.response.externe.PlanMitigationExterne;
import com.example.SIGR.dto.response.externe.RisqueRegistreExterne;
import com.example.SIGR.services.ExterneSigcraiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API en lecture seule consommée par le logiciel d'audit SIGCRAI
 * (observation IGF 2.4). Authentification par l'en-tête X-API-Key
 * (voir ApiKeyAuthenticationFilter) ; échange à sens unique.
 */
@RestController
@RequestMapping(value = "/api/externe", produces = MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAuthority('SIGCRAI')")
@Tag(
        name = "API externe SIGCRAI",
        description = "Lecture seule du registre des risques, des plans de mitigation et du plan d'audit. En-tête requis : X-API-Key."
)
public class ExterneSigcraiController {

    private final ExterneSigcraiService service;

    public ExterneSigcraiController(ExterneSigcraiService service) {
        this.service = service;
    }

    @GetMapping("/registre-risques")
    @Operation(summary = "Registre des risques (avec la dernière évaluation de chaque risque)")
    public ResponseEntity<List<RisqueRegistreExterne>> registreRisques(
            @Parameter(description = "Filtrer sur un ministère (code)")
            @RequestParam(required = false) String codeMinistere
    ) {
        return ResponseEntity.ok(service.registreRisques(codeMinistere));
    }

    @GetMapping("/plans-mitigation")
    @Operation(summary = "Plans de mitigation et leurs actions")
    public ResponseEntity<List<PlanMitigationExterne>> plansMitigation(
            @RequestParam(required = false) String codeMinistere
    ) {
        return ResponseEntity.ok(service.plansMitigation(codeMinistere));
    }

    @GetMapping("/plan-audit")
    @Operation(summary = "Plan d'audit")
    public ResponseEntity<List<PlanAuditExterne>> planAudit(
            @RequestParam(required = false) String codeMinistere
    ) {
        return ResponseEntity.ok(service.planAudit(codeMinistere));
    }
}
