package com.example.SIGR.controller;

import com.example.SIGR.dto.request.CategorieRisqueRequest;
import com.example.SIGR.dto.response.CategorieRisqueResponse;
import com.example.SIGR.services.CategorieRisqueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categories-risques")
@Tag(name = "Catégories de risques", description = "Référentiel ouvert des catégories de risques sectoriels (DGI)")
public class CategorieRisqueController {

    private final CategorieRisqueService service;

    public CategorieRisqueController(CategorieRisqueService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Catégories visibles (communes + ministère de l'utilisateur)")
    public List<CategorieRisqueResponse> lister(@RequestParam(defaultValue = "false") boolean actives) {
        return service.lister(actives);
    }

    @GetMapping("/{code}")
    public CategorieRisqueResponse obtenir(@PathVariable String code) {
        return service.obtenir(code);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public CategorieRisqueResponse creer(@RequestBody CategorieRisqueRequest request) {
        return service.creer(request);
    }

    @PutMapping("/{code}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public CategorieRisqueResponse modifier(@PathVariable String code, @RequestBody CategorieRisqueRequest request) {
        return service.modifier(code, request);
    }

    @DeleteMapping("/{code}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Void> supprimer(@PathVariable String code) {
        service.supprimer(code);
        return ResponseEntity.noContent().build();
    }
}
