package com.example.SIGR.controller;

import com.example.SIGR.dto.response.RepertoireProcessusLigne;
import com.example.SIGR.services.RepertoireProcessusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

/**
 * Répertoire des processus et répertoire synoptique des risques par
 * structure (observation INStaD n° 3). Lecture seule, pour tous les
 * profils authentifiés, dans le périmètre de leur ministère.
 */
@RestController
@RequestMapping("/api/repertoire-processus")
@Tag(name = "Répertoire des processus", description = "Répertoire des processus et synoptique des risques par structure")
public class RepertoireProcessusController {

    private final RepertoireProcessusService service;

    public RepertoireProcessusController(RepertoireProcessusService service) {
        this.service = service;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping
    @Operation(summary = "Lignes du répertoire (UA principale > UA parent > direction > processus > risques)")
    public ResponseEntity<List<RepertoireProcessusLigne>> lignes(
            @RequestParam(required = false) String codeMinistere
    ) {
        return ResponseEntity.ok(service.lignes(codeMinistere));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping(value = "/export/excel", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @Operation(summary = "Générer le répertoire (Excel : répertoire des processus + synoptique des risques)")
    public ResponseEntity<byte[]> exporterExcel(
            @RequestParam(required = false) String codeMinistere
    ) throws IOException {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=repertoire-processus.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(service.exporterExcel(codeMinistere));
    }
}
