package com.example.SIGR.controller;

import com.example.SIGR.entity.ImageReferentiel;
import com.example.SIGR.entity.ImageReferentiel.Type;
import com.example.SIGR.services.ImageReferentielService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Logos des ministères (/api/images/ministeres/{code}) et photos des agents
 * (/api/images/agents/{matricule}). Les listes renvoient les clés ayant une
 * image, pour ne demander que celles qui existent.
 */
@RestController
@RequestMapping("/api/images")
@Tag(name = "Images", description = "Logos des ministères et photos des agents")
public class ImageReferentielController {

    private final ImageReferentielService service;

    public ImageReferentielController(ImageReferentielService service) {
        this.service = service;
    }

    // ---------- Logos des ministères ----------

    @GetMapping("/ministeres")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Codes des ministères ayant un logo")
    public List<String> ministeresAvecLogo() {
        return service.listerCles(Type.LOGO_MINISTERE);
    }

    @GetMapping("/ministeres/{code}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Logo d'un ministère")
    public ResponseEntity<byte[]> logo(@PathVariable String code) {
        return image(service.lire(Type.LOGO_MINISTERE, code));
    }

    @PutMapping(value = "/ministeres/{code}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ADMIN')")
    @Operation(summary = "Enregistrer le logo d'un ministère (PNG ou JPEG, 3 Mo max)")
    public ResponseEntity<Void> deposerLogo(@PathVariable String code, @RequestParam("fichier") MultipartFile fichier) {
        service.enregistrer(Type.LOGO_MINISTERE, code, fichier);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/ministeres/{code}")
    @PreAuthorize("hasAuthority('ADMIN')")
    @Operation(summary = "Supprimer le logo d'un ministère")
    public ResponseEntity<Void> supprimerLogo(@PathVariable String code) {
        service.supprimer(Type.LOGO_MINISTERE, code);
        return ResponseEntity.noContent().build();
    }

    // ---------- Photos des agents ----------

    @GetMapping("/agents")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Matricules des agents visibles ayant une photo")
    public List<String> agentsAvecPhoto() {
        return service.listerCles(Type.PHOTO_AGENT);
    }

    @GetMapping("/agents/{matricule}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Photo d'un agent")
    public ResponseEntity<byte[]> photo(@PathVariable String matricule) {
        return image(service.lire(Type.PHOTO_AGENT, matricule));
    }

    @PutMapping(value = "/agents/{matricule}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Enregistrer la photo d'un agent (administrateur ou l'agent lui-même)")
    public ResponseEntity<Void> deposerPhoto(@PathVariable String matricule, @RequestParam("fichier") MultipartFile fichier) {
        service.enregistrer(Type.PHOTO_AGENT, matricule, fichier);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/agents/{matricule}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Supprimer la photo d'un agent")
    public ResponseEntity<Void> supprimerPhoto(@PathVariable String matricule) {
        service.supprimer(Type.PHOTO_AGENT, matricule);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<byte[]> image(ImageReferentiel i) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(i.getTypeMime()))
                .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(i.getContenu());
    }
}
