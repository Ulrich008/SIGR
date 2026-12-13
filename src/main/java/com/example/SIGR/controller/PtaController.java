package com.example.SIGR.controller;

import com.example.SIGR.dto.response.PtaPerimetreResponse;
import com.example.SIGR.dto.response.PtaResponse;
import com.example.SIGR.services.PtaExportService;
import com.example.SIGR.services.PtaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Plan de Travail Annuel relatif aux risques (INStaD n° 7) : aperçu puis
 * génération en Excel ou en PDF. Ouvert à tous les profils, sur leur périmètre.
 */
@RestController
@RequestMapping("/api/pta")
@Tag(name = "PTA risques", description = "Plan de Travail Annuel relatif aux risques")
public class PtaController {

    private final PtaService service;
    private final PtaExportService export;

    public PtaController(PtaService service, PtaExportService export) {
        this.service = service;
        this.export = export;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/perimetre")
    @Operation(summary = "Ministères et UA pour lesquels l'utilisateur peut générer un PTA")
    public List<PtaPerimetreResponse> perimetre() {
        return service.perimetre();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping
    @Operation(summary = "Aperçu du PTA d'un ministère (et d'une UA) pour une année")
    public PtaResponse apercu(@RequestParam String codeMinistere,
                              @RequestParam(required = false) String codeUnite,
                              @RequestParam(required = false) Integer annee) {
        return service.construire(codeMinistere, codeUnite, annee);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/excel")
    @Operation(summary = "Générer le PTA en Excel")
    public ResponseEntity<byte[]> excel(@RequestParam String codeMinistere,
                                        @RequestParam(required = false) String codeUnite,
                                        @RequestParam(required = false) Integer annee) {
        PtaResponse pta = service.construire(codeMinistere, codeUnite, annee);
        return fichier(export.excel(pta), nom(pta, "xlsx"),
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/pdf")
    @Operation(summary = "Générer le PTA en PDF")
    public ResponseEntity<byte[]> pdf(@RequestParam String codeMinistere,
                                      @RequestParam(required = false) String codeUnite,
                                      @RequestParam(required = false) Integer annee) {
        PtaResponse pta = service.construire(codeMinistere, codeUnite, annee);
        return fichier(export.pdf(pta), nom(pta, "pdf"), MediaType.APPLICATION_PDF);
    }

    private static String nom(PtaResponse pta, String extension) {
        String perimetre = (pta.sigleMinistere() != null && !pta.sigleMinistere().isBlank() ? pta.sigleMinistere() : pta.codeMinistere())
                + (pta.codeUnite() != null ? "_" + pta.codeUnite() : "");
        return ("PTA_Risques_" + perimetre + "_" + pta.annee() + "." + extension).replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static ResponseEntity<byte[]> fichier(byte[] contenu, String nom, MediaType type) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nom, StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION)
                .body(contenu);
    }
}
