package com.example.SIGR.controller;

import com.example.SIGR.dto.response.PreuveIndicateurResponse;
import com.example.SIGR.entity.PreuveIndicateur;
import com.example.SIGR.services.PreuveIndicateurService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/indicateurs-performance/{code}/preuves")
@Tag(
        name = "Preuves des indicateurs",
        description = "Pièces justificatives de la mise en œuvre des actions de mitigation (IGF 1.4)"
)
public class PreuveIndicateurController {

    private final PreuveIndicateurService service;

    public PreuveIndicateurController(PreuveIndicateurService service) {
        this.service = service;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Lister les preuves d'un indicateur (métadonnées)")
    public ResponseEntity<List<PreuveIndicateurResponse>> lister(@PathVariable String code) {
        return ResponseEntity.ok(service.lister(code));
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_ACTION')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Téléverser une preuve",
            description = "Formats acceptés : PDF, PNG, JPG, Word, Excel — 5 Mo maximum."
    )
    public ResponseEntity<PreuveIndicateurResponse> deposer(
            @PathVariable String code,
            @RequestParam("fichier") MultipartFile fichier,
            @RequestParam(value = "description", required = false) String description
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.deposer(code, fichier, description));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    @Operation(summary = "Télécharger une preuve")
    public ResponseEntity<byte[]> telecharger(@PathVariable String code, @PathVariable String id) {
        PreuveIndicateur preuve = service.telecharger(code, id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(preuve.getTypeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(preuve.getNomFichier(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(preuve.getContenu());
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_ACTION')")
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une preuve")
    public ResponseEntity<Void> supprimer(@PathVariable String code, @PathVariable String id) {
        service.supprimer(code, id);
        return ResponseEntity.noContent().build();
    }
}
