package com.example.SIGR.services;

import com.example.SIGR.dto.request.RecommandationExterneRequest;
import com.example.SIGR.dto.request.SuiviRecommandationExterneRequest;
import com.example.SIGR.dto.response.RecommandationExterneResponse;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.RecommandationExterneRepository;
import com.example.SIGR.repository.UniteAdministrativeRepository;
import com.example.SIGR.security.SecurityUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Recommandations issues d'autres périmètres (audit externe, IGFR, IGF,
 * Cour des comptes, PTF) : saisie, import (voir ImportDonneesService) et
 * suivi consolidé (observation INStaD n° 9).
 *
 * Saisie, import et suivi : CCI, Auditeur interne (et SUPER_ADMIN).
 * Consultation : profils de la gestion des risques, dans leur ministère.
 */
@Service
public class RecommandationExterneService {

    /** Profils autorisés à saisir, importer et suivre */
    public static final List<String> PROFILS_GESTION = List.of("SUPER_ADMIN", "CCI", "AUDITEUR");

    private final RecommandationExterneRepository repository;
    private final UniteAdministrativeRepository uniteRepository;

    public RecommandationExterneService(RecommandationExterneRepository repository,
                                        UniteAdministrativeRepository uniteRepository) {
        this.repository = repository;
        this.uniteRepository = uniteRepository;
    }

    @Transactional(readOnly = true)
    public List<RecommandationExterneResponse> lister(SourceRecommandation source) {
        List<RecommandationExterne> liste = source == null
                ? repository.findAllByOrderByCreatedAtDesc()
                : repository.findBySourceOrderByCreatedAtDesc(source);
        return liste.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public RecommandationExterneResponse obtenir(String code) {
        return toResponse(trouver(code));
    }

    @Transactional
    public RecommandationExterneResponse creer(RecommandationExterneRequest request) {
        exigerGestion();
        RecommandationExterne r = new RecommandationExterne()
                .setCode(genererCode(request.getSource()))
                .setStatutSuivi(StatutSuiviRecommandation.NON_ENTAME);
        appliquer(r, request);
        return toResponse(repository.save(r));
    }

    @Transactional
    public RecommandationExterneResponse modifier(String code, RecommandationExterneRequest request) {
        exigerGestion();
        RecommandationExterne r = trouver(code);
        appliquer(r, request);
        return toResponse(repository.save(r));
    }

    @Transactional
    public RecommandationExterneResponse enregistrerSuivi(String code, SuiviRecommandationExterneRequest request) {
        exigerGestion();
        RecommandationExterne r = trouver(code);
        r.setStatutSuivi(request.statutSuivi())
                .setCommentaireSuivi(vide(request.commentaire()))
                .setDateSuivi(LocalDate.now());
        return toResponse(repository.save(r));
    }

    @Transactional
    public void supprimer(String code) {
        exigerGestion();
        repository.delete(trouver(code));
    }

    // ================= OUTILS =================

    private void appliquer(RecommandationExterne r, RecommandationExterneRequest q) {
        UniteAdministrative unite = uniteRepository.findByCode(q.getCodeUnite().trim())
                .orElseThrow(() -> new RuntimeException("Unité administrative introuvable : " + q.getCodeUnite()));

        if (q.getDateRapport() != null && q.getEcheance() != null && q.getEcheance().isBefore(q.getDateRapport())) {
            throw new RuntimeException("L'échéance ne peut pas précéder la date du rapport.");
        }

        r.setSource(q.getSource())
                .setReference(vide(q.getReference()))
                .setMission(q.getMission().trim())
                .setDateRapport(q.getDateRapport())
                .setConstat(vide(q.getConstat()))
                .setRecommandation(q.getRecommandation().trim())
                .setPriorite(q.getPriorite())
                .setUnite(unite)
                .setResponsable(vide(q.getResponsable()))
                .setEcheance(q.getEcheance());
    }

    /** RE_<préfixe source>_<séquence sur 3 chiffres> */
    private String genererCode(SourceRecommandation source) {
        long n = repository.countBySource(source) + 1;
        String code;
        do {
            code = "RE_" + source.getPrefixe() + "_" + String.format("%03d", n++);
        } while (repository.existsByCode(code));
        return code;
    }

    private RecommandationExterne trouver(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Recommandation introuvable : " + code));
    }

    private static void exigerGestion() {
        if (PROFILS_GESTION.stream().noneMatch(SecurityUtils::hasAuthority)) {
            throw new AccessDeniedException("Seuls le CCI et l'Auditeur interne gèrent les recommandations externes.");
        }
    }

    private static String vide(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private RecommandationExterneResponse toResponse(RecommandationExterne r) {
        boolean realisee = r.getStatutSuivi() == StatutSuiviRecommandation.REALISEE;
        boolean enRetard = !realisee && r.getEcheance() != null && r.getEcheance().isBefore(LocalDate.now());
        return new RecommandationExterneResponse(
                r.getCode(),
                r.getSource(),
                r.getSource() != null ? r.getSource().getLibelle() : null,
                r.getReference(),
                r.getMission(),
                r.getDateRapport(),
                r.getConstat(),
                r.getRecommandation(),
                r.getPriorite(),
                r.getUnite() != null ? r.getUnite().getCode() : null,
                r.getUnite() != null ? r.getUnite().getLibelle() : null,
                r.getResponsable(),
                r.getEcheance(),
                enRetard,
                r.getStatutSuivi(),
                r.getCommentaireSuivi(),
                r.getDateSuivi(),
                r.getCreatedBy(),
                r.getCreatedAt()
        );
    }
}
