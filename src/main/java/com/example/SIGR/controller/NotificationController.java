package com.example.SIGR.controller;

import com.example.SIGR.dto.response.NotificationResponse;
import com.example.SIGR.security.SecurityUtils;
import com.example.SIGR.services.NotificationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Toutes les routes ne portent que sur les notifications de l'agent
 * connecté (matricule résolu via SecurityUtils) : aucune notion de
 * "voir les notifications d'un autre agent" n'existe ici, par design.
 */
@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** ?categorie=NOTIFICATION (événements) ou ALERTE (actions en attente au-delà du délai) ; sans paramètre : tout */
    @GetMapping
    public List<NotificationResponse> getMesNotifications(
            @RequestParam(required = false) com.example.SIGR.entity.CategorieNotification categorie) {
        return notificationService.listerPourAgent(SecurityUtils.getCurrentUser(), categorie);
    }

    /** Super admin : notifications ou alertes de tous les agents d'un ministère (lecture seule) */
    @GetMapping("/ministere/{codeMinistere}")
    @PreAuthorize("hasAuthority('SUPER_ADMIN')")
    public List<NotificationResponse> getParMinistere(
            @PathVariable String codeMinistere,
            @RequestParam(required = false) com.example.SIGR.entity.CategorieNotification categorie) {
        return notificationService.listerPourMinistere(codeMinistere, categorie);
    }

    /** Compteurs non lus : total, notifications et alertes */
    @GetMapping("/non-lues/nombre")
    public Map<String, Long> getNombreNonLues() {
        String m = SecurityUtils.getCurrentUser();
        long notifications = notificationService.compterNonLuesPourAgent(m, com.example.SIGR.entity.CategorieNotification.NOTIFICATION);
        long alertes = notificationService.compterNonLuesPourAgent(m, com.example.SIGR.entity.CategorieNotification.ALERTE);
        return Map.of("nonLues", notifications + alertes, "notifications", notifications, "alertes", alertes);
    }

    @GetMapping("/{id}")
    public NotificationResponse getParId(@PathVariable String id) {
        return notificationService.obtenirParId(id, SecurityUtils.getCurrentUser());
    }

    @PatchMapping("/{id}/lu")
    public NotificationResponse marquerCommeLue(@PathVariable String id) {
        return notificationService.marquerCommeLue(id, SecurityUtils.getCurrentUser());
    }

    @PatchMapping("/tout-lu")
    public void marquerToutesCommeLues(
            @RequestParam(required = false) com.example.SIGR.entity.CategorieNotification categorie) {
        notificationService.marquerToutesCommeLues(SecurityUtils.getCurrentUser(), categorie);
    }
}
