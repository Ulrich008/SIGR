package com.example.SIGR.controller;

import com.example.SIGR.entity.ParametreSysteme;
import com.example.SIGR.services.ParametreSystemeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/parametres")
@Tag(name = "Paramètres système", description = "Délais de session, alertes et relances (DGI)")
public class ParametreSystemeController {

    private final ParametreSystemeService service;

    public ParametreSystemeController(ParametreSystemeService service) {
        this.service = service;
    }

    public record ParametreResponse(String cle, String valeur, String libelle, String description,
                                    Integer min, Integer max, Integer defaut, String modifiePar,
                                    java.time.LocalDateTime modifieLe) {}

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    @Operation(summary = "Liste des paramètres système")
    public List<ParametreResponse> lister() {
        return service.lister().stream().map(this::toResponse).toList();
    }

    @PutMapping("/{cle}")
    @PreAuthorize("hasAuthority('ADMIN')")
    @Operation(summary = "Modifier un paramètre système")
    public ParametreResponse modifier(@PathVariable String cle, @RequestBody Map<String, String> body) {
        return toResponse(service.modifier(cle, body.get("valeur")));
    }

    /** Délais de session, lus par le frontend de tout utilisateur connecté */
    @GetMapping("/session")
    @Operation(summary = "Délais de session applicables")
    public Map<String, Integer> session() {
        return Map.of(
                "inactiviteMinutes", service.getInt(ParametreSystemeService.SESSION_INACTIVITE_MINUTES),
                "preavisMinutes", service.getInt(ParametreSystemeService.SESSION_PREAVIS_MINUTES),
                "dureeJetonMinutes", service.getInt(ParametreSystemeService.SESSION_DUREE_JETON_MINUTES)
        );
    }

    private ParametreResponse toResponse(ParametreSysteme p) {
        ParametreSystemeService.Definition d = service.definition(p.getCle());
        return new ParametreResponse(p.getCle(), p.getValeur(),
                d != null ? d.libelle() : p.getLibelle(),
                d != null ? d.description() : p.getDescription(),
                d != null ? d.min() : null, d != null ? d.max() : null, d != null ? d.defaut() : null,
                p.getUpdatedBy(), p.getUpdatedAt());
    }
}
