package com.example.SIGR.services;

import com.example.SIGR.entity.JournalSecurite;
import com.example.SIGR.entity.TypeEvenementSecurite;
import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.JournalSecuriteRepository;
import com.example.SIGR.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * DGI : écriture et consultation du journal de sécurité. L'écriture se
 * fait dans sa propre transaction : un échec de connexion (qui lève une
 * exception) est tout de même tracé, et un incident du journal ne bloque
 * jamais l'opération métier.
 */
@Service
public class JournalSecuriteService {

    private static final Logger log = LoggerFactory.getLogger(JournalSecuriteService.class);

    /** Borne basse « depuis toujours » des recherches */
    private static final LocalDateTime DEBUT = LocalDateTime.of(2000, 1, 1, 0, 0);

    private final JournalSecuriteRepository repository;
    private final AgentRepository agentRepository;

    public JournalSecuriteService(JournalSecuriteRepository repository, AgentRepository agentRepository) {
        this.repository = repository;
        this.agentRepository = agentRepository;
    }

    /** Événement dont l'auteur est l'utilisateur connecté */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enregistrer(TypeEvenementSecurite type, String matriculeCible, String details) {
        enregistrerPar(type, SecurityUtils.getCurrentUser(), matriculeCible, details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enregistrerPar(TypeEvenementSecurite type, String matriculeAuteur, String matriculeCible, String details) {
        try {
            String codeMinistere = matriculeCible != null
                    ? agentRepository.findCodeMinistereByMatricule(matriculeCible)
                    : null;
            repository.save(new JournalSecurite(type, matriculeAuteur, matriculeCible, codeMinistere, details, adresseIp()));
        } catch (RuntimeException e) {
            log.error("Écriture impossible dans le journal de sécurité ({})", type, e);
        }
    }

    /**
     * Consultation du journal : le super administrateur voit tout,
     * l'administrateur uniquement les comptes de son ministère.
     */
    @Transactional(readOnly = true)
    public Page<JournalSecurite> rechercher(String matricule, List<TypeEvenementSecurite> types,
                                            Integer jours, int page, int taille) {
        String codeMinistere = SecurityUtils.hasAuthority("SUPER_ADMIN") ? null : SecurityUtils.getCurrentMinistereCode();
        if (!SecurityUtils.hasAuthority("SUPER_ADMIN") && codeMinistere == null) {
            throw new RuntimeException("Aucun ministère n'est rattaché à votre compte.");
        }
        Collection<TypeEvenementSecurite> filtreTypes = types == null || types.isEmpty()
                ? Arrays.asList(TypeEvenementSecurite.values()) : types;
        LocalDateTime depuis = jours != null && jours > 0 ? LocalDateTime.now().minusDays(jours) : DEBUT;
        return repository.rechercher(codeMinistere, vide(matricule), filtreTypes, depuis,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, taille), 200)));
    }

    /** Historique des habilitations d'un compte */
    @Transactional(readOnly = true)
    public Page<JournalSecurite> historiqueHabilitations(String matricule, int page, int taille) {
        List<TypeEvenementSecurite> types = Arrays.stream(TypeEvenementSecurite.values())
                .filter(TypeEvenementSecurite::isHabilitation).toList();
        return rechercherCible(matricule, types, page, taille);
    }

    private Page<JournalSecurite> rechercherCible(String matricule, List<TypeEvenementSecurite> types, int page, int taille) {
        String codeMinistere = SecurityUtils.hasAuthority("SUPER_ADMIN") ? null : SecurityUtils.getCurrentMinistereCode();
        return repository.rechercher(codeMinistere, matricule, types, DEBUT,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, taille), 200)));
    }

    private static String vide(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String adresseIp() {
        try {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                HttpServletRequest req = attrs.getRequest();
                String fwd = req.getHeader("X-Forwarded-For");
                return fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : req.getRemoteAddr();
            }
        } catch (RuntimeException ignored) {
            // hors requête HTTP
        }
        return null;
    }
}
