package com.example.SIGR.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Authentification machine à machine du logiciel d'audit SIGCRAI
 * (observation IGF 2.4) par l'en-tête X-API-Key, uniquement sur
 * /api/externe/**. Une clé valide donne l'autorité SIGCRAI, seule
 * autorisée sur ces routes (voir SecurityConfig).
 *
 * Si aucune clé n'est configurée (app.sigcrai.api-key vide), l'API externe
 * est désactivée de fait : aucune requête ne peut s'y authentifier.
 *
 * Volontairement non annoté @Component : il est instancié par
 * SecurityConfig, pour ne pas être aussi enregistré automatiquement comme
 * filtre de servlet global par Spring Boot.
 */
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String EN_TETE = "X-API-Key";
    public static final String AUTORITE = "SIGCRAI";
    public static final String PREFIXE_CHEMIN = "/api/externe/";

    private final byte[] cleAttendue;

    public ApiKeyAuthenticationFilter(String cleConfiguree) {
        this.cleAttendue = cleConfiguree == null || cleConfiguree.isBlank()
                ? null
                : cleConfiguree.trim().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + PREFIXE_CHEMIN);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String cleRecue = request.getHeader(EN_TETE);

        if (cleAttendue != null && cleRecue != null
                // Comparaison en temps constant (pas de fuite par le timing)
                && MessageDigest.isEqual(cleAttendue, cleRecue.trim().getBytes(StandardCharsets.UTF_8))) {

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    AUTORITE, null, List.of(new SimpleGrantedAuthority(AUTORITE))
            );
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }
}
