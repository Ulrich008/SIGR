package com.example.SIGR.controller;

import com.example.SIGR.entity.JournalSecurite;
import com.example.SIGR.entity.TypeEvenementSecurite;
import com.example.SIGR.services.JournalSecuriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/journal-securite")
@Tag(name = "Journal de sécurité", description = "Habilitations, connexions et accès aux données personnelles (DGI)")
public class JournalSecuriteController {

    private final JournalSecuriteService service;

    public JournalSecuriteController(JournalSecuriteService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    @Operation(summary = "Rechercher dans le journal (administrateur : comptes de son ministère)")
    public Page<JournalSecurite> rechercher(
            @RequestParam(required = false) String matricule,
            @RequestParam(required = false) List<TypeEvenementSecurite> types,
            @RequestParam(required = false) Integer jours,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int taille) {
        return service.rechercher(matricule, types, jours, page, taille);
    }
}
