package com.example.SIGR.controller;

import com.example.SIGR.dto.response.CampagneActualisationResponse;
import com.example.SIGR.entity.CampagneActualisation;
import com.example.SIGR.services.CampagneActualisationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Campagnes semestrielles d'actualisation de la cartographie (INStaD n° 4) */
@RestController
@RequestMapping("/api/campagnes-actualisation")
@Tag(name = "Campagnes d'actualisation", description = "Actualisation semestrielle de la cartographie des risques")
public class CampagneActualisationController {

    private final CampagneActualisationService service;

    public CampagneActualisationController(CampagneActualisationService service) {
        this.service = service;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping
    @Operation(summary = "Historique des campagnes du ministère")
    public List<CampagneActualisationResponse> lister() {
        return service.lister();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/semestre-courant")
    @Operation(summary = "Semestre courant et état de lancement de sa campagne")
    public Map<String, Object> semestreCourant() {
        return service.semestreCourant();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}")
    @Operation(summary = "Détail d'une campagne : avancement par risque, ou version figée si clôturée")
    public CampagneActualisationResponse obtenir(@PathVariable String code) {
        return service.obtenir(code);
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CMMR')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Lancer la campagne du semestre (note du SGM obligatoire)")
    public ResponseEntity<CampagneActualisationResponse> lancer(
            @RequestParam Integer annee,
            @RequestParam Integer semestre,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateLimite,
            @RequestParam(required = false) String instructions,
            @RequestParam(required = false) String noteReference,
            @RequestParam(required = false) String codeMinistere,
            @RequestParam(value = "note", required = false) MultipartFile note) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.lancer(annee, semestre, dateLimite, instructions, noteReference, codeMinistere, note));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'CMMR')")
    @PatchMapping("/{code}/cloture")
    @Operation(summary = "Clôturer la campagne et figer la version de la cartographie")
    public CampagneActualisationResponse cloturer(@PathVariable String code) {
        return service.cloturer(code);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}/note")
    @Operation(summary = "Télécharger la note du SGM")
    public ResponseEntity<byte[]> note(@PathVariable String code) {
        CampagneActualisation c = service.note(code);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(c.getNoteTypeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(c.getNoteNomFichier(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(c.getNote().getContenu());
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}/export/excel")
    @Operation(summary = "Exporter l'avancement (ou la version figée) en Excel")
    public ResponseEntity<byte[]> exporter(@PathVariable String code) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("campagne_" + code.toLowerCase() + ".xlsx", StandardCharsets.UTF_8).build().toString())
                .body(service.exporterExcel(code));
    }
}
