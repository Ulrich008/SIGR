package com.example.SIGR.security;

import com.example.SIGR.repository.AgentRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;

@Component
public class SecurityUtils {

    private final AgentRepository agentRepository;
    private static AgentRepository staticAgentRepository;

    public SecurityUtils(AgentRepository agentRepository) {
        this.agentRepository = agentRepository;
        SecurityUtils.staticAgentRepository = agentRepository;
    }

    public static String getCurrentUser() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof User user) {
            return user.getUsername(); // matricule
        }
        return null;
    }

    public static String getCurrentRole() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }
        return authentication.getAuthorities()
                .stream()
                .findFirst()
                .map(Object::toString)
                .orElse(null);
    }

    /**
     * Vérifie si l'utilisateur courant possède une autorité précise
     * (ex: "SUPER_ADMIN"). Utilisé pour les contournements globaux
     * (super-admin) qui ne doivent pas dépendre de l'ordre non garanti
     * d'un Set<GrantedAuthority>.
     */
    public static boolean hasAuthority(String authority) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities()
                .stream()
                .anyMatch(a -> a.getAuthority().equals(authority));
    }

    /**
     * Recherche le ministère de l'utilisateur courant en se retrouvant
     * lui-même via son matricule. Passe par une requête SQL native
     * (AgentRepository.findCodeMinistereByMatricule) plutôt que par
     * findByMatricule : une requête dérivée JPQL respecte le filtre
     * Hibernate "ministereFilter" actif sur la session, alors que c'est
     * précisément ce filtre que cette méthode sert à calculer. En passant
     * par le filtre, un blocage auto-référentiel serait possible. Une
     * requête native est entièrement immunisée contre ce filtre.
     */
    public static String getCurrentMinistereCode() {
        String matricule = getCurrentUser();
        if (matricule == null) {
            return null;
        }

        return staticAgentRepository.findCodeMinistereByMatricule(matricule);
    }

    /**
     * Code (métier) de l'unité administrative de l'utilisateur courant, sur
     * le même principe que getCurrentMinistereCode() (requête native pour
     * rester immunisé au filtre Hibernate qu'elle sert justement à
     * calculer). Utilisé pour le cantonnement du Correspondant Risque à sa
     * propre UA (voir MinistereInterceptor / filtre "uaFilter").
     */
    public static String getCurrentCodeUnite() {
        String matricule = getCurrentUser();
        if (matricule == null) {
            return null;
        }

        return staticAgentRepository.findCodeUniteByMatricule(matricule);
    }

    /**
     * Code du profil de l'utilisateur courant
     */
    public static String getCurrentProfilCode() {
        String matricule = getCurrentUser();
        if (matricule == null) {
            return null;
        }

        try {
            com.example.SIGR.entity.Agent agent = staticAgentRepository.findByMatricule(matricule).orElse(null);
            if (agent != null && agent.getProfil() != null) {
                return agent.getProfil().getCode();
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    /**
     * Vérifie si l'utilisateur courant a un profil spécifique
     */
    public static boolean hasProfil(String profilCode) {
        String currentProfilCode = getCurrentProfilCode();
        return currentProfilCode != null && currentProfilCode.equals(profilCode);
    }

    /**
     * Vérifie si l'utilisateur courant est un ADMIN_DELEGUE (par profil)
     */
    public static boolean isAdminDelegue() {
        return hasProfil("ADMIN_DELEGUE");
    }

    /**
     * Vérifie si l'utilisateur courant est un SUPER_ADMIN (par rôle)
     */
    public static boolean isSuperAdmin() {
        return hasAuthority("SUPER_ADMIN");
    }

    /**
     * Vérifie si une entité a été créée par un SUPER_ADMIN
     * (utilisé pour empêcher ADMIN_DELEGUE de modifier/supprimer les données SUPER_ADMIN)
     */
    public static boolean isCreatedBySuperAdmin(String createdBy) {
        if (createdBy == null) {
            return false;
        }
        // createdBy contient le matricule de l'utilisateur qui a créé l'entité
        // On doit vérifier si ce matricule correspond à un agent avec le rôle SUPER_ADMIN
        if (staticAgentRepository == null) {
            return false;
        }
        try {
            com.example.SIGR.entity.Agent agent = staticAgentRepository.findByMatricule(createdBy).orElse(null);
            return agent != null && agent.getRole() == com.example.SIGR.entity.Role.SUPER_ADMIN;
        } catch (Exception e) {
            return false;
        }
    }
}