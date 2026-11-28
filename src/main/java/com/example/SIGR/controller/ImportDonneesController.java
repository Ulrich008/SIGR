package com.example.SIGR.controller;

import com.example.SIGR.dto.response.ImportRapportResponse;
import com.example.SIGR.services.ImportDonneesService;
import com.example.SIGR.services.ImportDonneesService.TypeImport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports")
@Tag(name = "Import de données", description = "Import Excel/CSV des processus, risques, plans et actions (DGI)")
public class ImportDonneesController {

    private final ImportDonneesService service;

    public ImportDonneesController(ImportDonneesService service) {
        this.service = service;
    }

    @GetMapping("/{type}/modele")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Télécharger le modèle Excel normalisé")
    public ResponseEntity<byte[]> modele(@PathVariable TypeImport type) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"modele_import_" + type.name().toLowerCase() + ".xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(service.modele(type));
    }

    @PostMapping(value = "/{type}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Analyser (simulation=true) ou importer un fichier",
            description = "Tout ou rien : rien n'est enregistré tant qu'une anomalie subsiste. Le rapport liste les anomalies par ligne.")
    public ImportRapportResponse importer(@PathVariable TypeImport type,
                                          @RequestParam("file") MultipartFile file,
                                          @RequestParam(defaultValue = "true") boolean simulation) {
        return service.importer(type, file, simulation);
    }
}
