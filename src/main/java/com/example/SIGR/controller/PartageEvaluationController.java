package com.example.SIGR.controller;

import com.example.SIGR.dto.request.PartageEvaluationRequest;
import com.example.SIGR.dto.request.ReponsePartageRequest;
import com.example.SIGR.dto.response.PartageEvaluationResponse;
import com.example.SIGR.dto.response.PratiqueTransferableResponse;
import com.example.SIGR.dto.response.StructurePartageResponse;
import com.example.SIGR.entity.PiecePartageEvaluation;
import com.example.SIGR.services.PartageEvaluationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

/**
 * Partage d'une évaluation de risque avec une autre structure, qui prend en
 * charge une partie du risque (stratégie « Transférer (ou partager) »).
 */
@RestController
@RequestMapping("/api/partages-evaluation")
@Tag(name = "Partage d'évaluations", description = "Transfert d'une partie d'un risque à une autre structure")
public class PartageEvaluationController {

    private final PartageEvaluationService service;

    public PartageEvaluationController(PartageEvaluationService service) {
        this.service = service;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/evaluation/{codeEvaluation}")
    @Operation(summary = "Partages d'une évaluation")
    public List<PartageEvaluationResponse> pourEvaluation(@PathVariable String codeEvaluation) {
        return service.pourEvaluation(codeEvaluation);
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_RISQUES')")
    @GetMapping("/evaluation/{codeEvaluation}/structures")
    @Operation(summary = "Structures pouvant recevoir le partage de l'évaluation")
    public List<StructurePartageResponse> structures(@PathVariable String codeEvaluation) {
        return service.structures(codeEvaluation);
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_RISQUES')")
    @GetMapping("/evaluation/{codeEvaluation}/pratiques")
    @Operation(summary = "Bonnes pratiques inexistantes transférables (transfert partiel)")
    public List<PratiqueTransferableResponse> pratiques(@PathVariable String codeEvaluation) {
        return service.pratiques(codeEvaluation);
    }

    @PreAuthorize("hasAnyAuthority('SUPER_ADMIN', 'MANAGER_RISQUE', 'CORRESPONDANT_RISQUE', 'RESPONSABLE_RISQUES')")
    @PostMapping(value = "/evaluation/{codeEvaluation}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Transférer tout ou partie du risque à une autre structure",
            description = "Partie « donnees » : JSON du partage ; parties « fichiers » : pièces justificatives (5 au plus, 5 Mo chacune).")
    public ResponseEntity<PartageEvaluationResponse> partager(
            @PathVariable String codeEvaluation,
            @Valid @RequestPart("donnees") PartageEvaluationRequest request,
            @RequestPart(value = "fichiers", required = false) List<MultipartFile> fichiers) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.partager(codeEvaluation, request, fichiers));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{code}/pieces/{id}")
    @Operation(summary = "Télécharger une pièce justificative du partage")
    public ResponseEntity<byte[]> piece(@PathVariable String code, @PathVariable String id) {
        PiecePartageEvaluation piece = service.piece(code, id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(piece.getTypeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(piece.getNomFichier(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(piece.getContenu());
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/recus")
    @Operation(summary = "Partages reçus par ma structure / mon ministère")
    public List<PartageEvaluationResponse> recus() {
        return service.recus();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/envoyes")
    @Operation(summary = "Partages envoyés par ma structure / mon ministère")
    public List<PartageEvaluationResponse> envoyes() {
        return service.envoyes();
    }

    @PreAuthorize("isAuthenticated()")
    @PatchMapping("/{code}/reponse")
    @Operation(summary = "Accepter ou refuser un partage reçu")
    public PartageEvaluationResponse repondre(@PathVariable String code, @Valid @RequestBody ReponsePartageRequest request) {
        return service.repondre(code, request);
    }

    @PreAuthorize("isAuthenticated()")
    @PatchMapping("/{code}/annuler")
    @Operation(summary = "Annuler un partage en attente")
    public PartageEvaluationResponse annuler(@PathVariable String code) {
        return service.annuler(code);
    }
}
