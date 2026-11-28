package com.example.SIGR.controller;

import com.example.SIGR.dto.response.PreuveIndicateurDetailResponse;
import com.example.SIGR.services.PreuveIndicateurService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Vue transversale des preuves de mise en œuvre (IGF 1.4) : toutes les
 * preuves du périmètre de l'utilisateur, ou celles d'un plan / d'une action.
 * Le dépôt, le téléchargement et la suppression restent sur
 * /api/indicateurs-performance/{code}/preuves.
 */
@RestController
@RequestMapping("/api/preuves-indicateurs")
@Tag(name = "Preuves des indicateurs", description = "Pièces justificatives de la mise en œuvre des actions de mitigation (IGF 1.4)")
public class PreuvesIndicateursController {

    private final PreuveIndicateurService service;

    public PreuvesIndicateursController(PreuveIndicateurService service) {
        this.service = service;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping
    @Operation(summary = "Lister les preuves avec leur contexte (indicateur, plan, action)")
    public ResponseEntity<List<PreuveIndicateurDetailResponse>> lister(
            @RequestParam(required = false) String codePlan,
            @RequestParam(required = false) String codeAction) {
        return ResponseEntity.ok(service.listerTout(codePlan, codeAction));
    }
}
