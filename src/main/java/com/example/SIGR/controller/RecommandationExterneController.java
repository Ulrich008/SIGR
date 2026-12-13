package com.example.SIGR.controller;

import com.example.SIGR.dto.request.RecommandationExterneRequest;
import com.example.SIGR.dto.request.SuiviRecommandationExterneRequest;
import com.example.SIGR.dto.response.RecommandationExterneResponse;
import com.example.SIGR.entity.SourceRecommandation;
import com.example.SIGR.services.RecommandationExterneService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Recommandations d'autres périmètres : audit externe, IGFR, IGF, Cour des
 * comptes, PTF (observation INStaD n° 9). L'import Excel passe par
 * /api/imports/RECO_xxx (voir ImportDonneesService).
 */
@RestController
@RequestMapping("/api/recommandations-externes")
@Tag(name = "Recommandations externes", description = "Suivi des recommandations audit externe, IGFR, IGF, Cour des comptes, PTF")
public class RecommandationExterneController {

    private final RecommandationExterneService service;

    public RecommandationExterneController(RecommandationExterneService service) {
        this.service = service;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping
    @Operation(summary = "Lister les recommandations (toutes, ou d'une source)")
    public List<RecommandationExterneResponse> lister(@RequestParam(required = false) SourceRecommandation source) {
        return service.lister(source);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}")
    @Operation(summary = "Détail d'une recommandation")
    public RecommandationExterneResponse obtenir(@PathVariable String code) {
        return service.obtenir(code);
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI', 'AUDITEUR')")
    @PostMapping
    @Operation(summary = "Saisir une recommandation")
    public ResponseEntity<RecommandationExterneResponse> creer(@Valid @RequestBody RecommandationExterneRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(request));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI', 'AUDITEUR')")
    @PutMapping("/{code}")
    @Operation(summary = "Modifier une recommandation")
    public RecommandationExterneResponse modifier(@PathVariable String code,
                                                  @Valid @RequestBody RecommandationExterneRequest request) {
        return service.modifier(code, request);
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI', 'AUDITEUR')")
    @PatchMapping("/{code}/suivi")
    @Operation(summary = "Mettre à jour le suivi (statut d'avancement et commentaire)")
    public RecommandationExterneResponse suivi(@PathVariable String code,
                                               @Valid @RequestBody SuiviRecommandationExterneRequest request) {
        return service.enregistrerSuivi(code, request);
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI', 'AUDITEUR')")
    @DeleteMapping("/{code}")
    @Operation(summary = "Supprimer une recommandation")
    public ResponseEntity<Void> supprimer(@PathVariable String code) {
        service.supprimer(code);
        return ResponseEntity.noContent().build();
    }
}
