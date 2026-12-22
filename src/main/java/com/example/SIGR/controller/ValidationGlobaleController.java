package com.example.SIGR.controller;

import com.example.SIGR.dto.request.AvisRisqueRequest;
import com.example.SIGR.dto.request.ValidationGlobaleRequest;
import com.example.SIGR.dto.response.RisqueResponse;
import com.example.SIGR.dto.response.ValidationGlobaleResponse;
import com.example.SIGR.services.RisqueService;
import com.example.SIGR.services.ValidationGlobaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Validation globale (IGF 2.3) : consolidation par le CCI, validation
 * globale par le DG, puis validation finale par le SGM (président du CMMR).
 */
@RestController
@RequestMapping("/api/validations-globales")
@Tag(name = "Validation globale", description = "Consolidation CCI -> DG -> SGM / CMMR (IGF 2.3)")
public class ValidationGlobaleController {

    private final ValidationGlobaleService service;
    private final RisqueService risqueService;

    public ValidationGlobaleController(ValidationGlobaleService service, RisqueService risqueService) {
        this.service = service;
        this.risqueService = risqueService;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}/risques")
    @Operation(summary = "Risques d'un bloc : entrés en cartographie définitive (bloc validé) ou à transmettre (bloc en cours)")
    public ResponseEntity<List<RisqueResponse>> risques(@PathVariable String code) {
        ValidationGlobaleResponse bloc = service.obtenir(code);
        boolean valide = bloc.etape == com.example.SIGR.entity.EtapeBloc.VALIDEE;
        return ResponseEntity.ok(risqueService.getParBlocValidation(bloc.code, bloc.codeMinistere, valide));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping
    @Operation(summary = "Lister les blocs de validation globale")
    public ResponseEntity<List<ValidationGlobaleResponse>> lister() {
        return ResponseEntity.ok(service.lister());
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/consolidation")
    @Operation(summary = "État de la consolidation du ministère (éléments validés / bloquants)")
    public ResponseEntity<ValidationGlobaleResponse.EtatConsolidationResponse> etatConsolidation(
            @RequestParam(required = false) String codeMinistere
    ) {
        return ResponseEntity.ok(service.etatConsolidation(codeMinistere));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}")
    @Operation(summary = "Détail d'un bloc de validation globale")
    public ResponseEntity<ValidationGlobaleResponse> obtenir(@PathVariable String code) {
        return ResponseEntity.ok(service.obtenir(code));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI')")
    @PostMapping
    @Operation(summary = "Ouvrir la consolidation (CCI)")
    public ResponseEntity<ValidationGlobaleResponse> creer(@RequestBody ValidationGlobaleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(request));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI')")
    @PatchMapping("/{code}/transmettre")
    @Operation(summary = "Transmettre le bloc consolidé au DG (CCI)",
            description = "Refusé tant qu'un processus, risque, évaluation ou plan du ministère n'est pas validé.")
    public ResponseEntity<ValidationGlobaleResponse> transmettre(@PathVariable String code) {
        return ResponseEntity.ok(service.transmettreAuDg(code));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'RESPONSABLE_RISQUES', 'CMMR')")
    @PatchMapping("/{code}/avis")
    @Operation(summary = "Avis du DG (validation globale) ou du SGM / CMMR (validation finale)",
            description = "Valider par le DG envoie le bloc au SGM (CMMR) ; valider par le CMMR est la validation finale. Différer ou rejeter (motif obligatoire) ramène le bloc en consolidation chez le CCI.")
    public ResponseEntity<ValidationGlobaleResponse> avis(
            @PathVariable String code,
            @Valid @RequestBody AvisRisqueRequest request
    ) {
        return ResponseEntity.ok(service.rendreAvis(code, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CCI')")
    @DeleteMapping("/{code}")
    @Operation(summary = "Supprimer un bloc encore en consolidation (CCI)")
    public ResponseEntity<Void> supprimer(@PathVariable String code) {
        service.supprimer(code);
        return ResponseEntity.noContent().build();
    }
}
