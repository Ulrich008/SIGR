package com.example.SIGR.services;

import com.example.SIGR.entity.TypeEvenementSecurite;

import com.example.SIGR.dto.request.ForgotPasswordRequest;
import com.example.SIGR.dto.request.LoginRequest;
import com.example.SIGR.dto.request.ResetPasswordRequest;
import com.example.SIGR.dto.response.LoginResponse;

import com.example.SIGR.entity.Agent;
import com.example.SIGR.entity.PasswordResetToken;

import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.PasswordResetTokenRepository;

import com.example.SIGR.security.JwtService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthServiceImpl implements AuthService {

    /** Durée de validité d'un lien de réinitialisation de mot de passe. */
    private static final int DUREE_VALIDITE_TOKEN_HEURES = 1;

    private final AgentRepository agentRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailService emailService;
    private final JournalSecuriteService journal;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    public AuthServiceImpl(
            AgentRepository agentRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailService emailService,
            JournalSecuriteService journal
    ) {
        this.journal = journal;
        this.agentRepository = agentRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailService = emailService;
    }

    @Override
    public LoginResponse login(LoginRequest request) {

        // Recherche de l'agent
        Agent agent = agentRepository
                .findByMatricule(request.getMatricule())
                .orElse(null);

        if (agent == null) {
            // DGI : historique des connexions, y compris les échecs
            journal.enregistrerPar(TypeEvenementSecurite.CONNEXION_ECHOUEE, null, null,
                    "Matricule inconnu : " + tronquer(request.getMatricule()));
            throw new RuntimeException("Matricule ou mot de passe incorrect");
        }

        // Vérification du compte
        if (agent.isRevoque()) {
            journal.enregistrerPar(TypeEvenementSecurite.CONNEXION_ECHOUEE, agent.getMatricule(), agent.getMatricule(),
                    "Tentative de connexion sur un compte révoqué");
            throw new RuntimeException("Votre compte a été révoqué");
        }

        if (Boolean.FALSE.equals(agent.getEnabled())) {

            journal.enregistrerPar(TypeEvenementSecurite.CONNEXION_ECHOUEE, agent.getMatricule(), agent.getMatricule(),
                    "Tentative de connexion sur un compte suspendu");
            throw new RuntimeException(
                    "Votre compte est désactivé"
            );
        }

        // Vérification mot de passe
        boolean passwordMatches =
                passwordEncoder.matches(
                        request.getPassword(),
                        agent.getPassword()
                );

        if (!passwordMatches) {

            journal.enregistrerPar(TypeEvenementSecurite.CONNEXION_ECHOUEE, agent.getMatricule(), agent.getMatricule(),
                    "Mot de passe incorrect");
            throw new RuntimeException(
                    "Matricule ou mot de passe incorrect"
            );
        }

        journal.enregistrerPar(TypeEvenementSecurite.CONNEXION_REUSSIE, agent.getMatricule(), agent.getMatricule(), null);
        return reponseConnexion(agent);
    }

    private static String tronquer(String v) {
        if (v == null) return "";
        return v.length() > 50 ? v.substring(0, 50) : v;
    }

    /**
     * DGI (délai de connexion) : renouvelle le jeton de l'agent connecté,
     * appelé par le frontend tant que l'utilisateur est actif. Refusé si
     * le compte a été suspendu ou révoqué entre-temps.
     */
    @Override
    public LoginResponse renouveler() {
        String matricule = com.example.SIGR.security.SecurityUtils.getCurrentUser();
        if (matricule == null) {
            throw new RuntimeException("Session expirée, veuillez vous reconnecter (compte non authentifié)");
        }
        Agent agent = agentRepository.findByMatricule(matricule)
                .orElseThrow(() -> new RuntimeException("Session expirée, veuillez vous reconnecter (compte introuvable)"));
        if (Boolean.FALSE.equals(agent.getEnabled()) || agent.isRevoque()) {
            throw new RuntimeException("Votre compte est désactivé");
        }
        return reponseConnexion(agent);
    }

    private LoginResponse reponseConnexion(Agent agent) {
        // Génération du token
        String token = jwtService.generateToken(
                agent.getMatricule(),
                agent.getRole().name()
        );

        // Réponse
        return new LoginResponse(
                token,
                agent.getMatricule(),
                agent.getNom(),
                agent.getPrenoms(),
                agent.getRole().name(),
                agent.getProfil() != null ? agent.getProfil().getCode() : null,
                agent.getProfil() != null ? agent.getProfil().getLibelle() : null,
                agent.getUnite() != null ? agent.getUnite().getCode() : null,
                agent.getMinistere() != null ? agent.getMinistere().getCode() : null
        );
    }

    // ================= MOT DE PASSE OUBLIÉ =================

    @Override
    public void motDePasseOublie(ForgotPasswordRequest request) {

        Optional<Agent> agentOpt = agentRepository.findByMatricule(request.getMatricule());

        // Ne jamais informer l'appelant si le matricule existe ou non, ni
        // s'il dispose d'un email — la réponse HTTP renvoyée par
        // AuthController est identique dans tous les cas.
        if (agentOpt.isEmpty()) {
            return;
        }

        Agent agent = agentOpt.get();

        if (agent.getEmail() == null || agent.getEmail().isBlank()) {
            return;
        }

        // Une nouvelle demande invalide toute demande précédente non utilisée.
        passwordResetTokenRepository.deleteByAgent_Matricule(agent.getMatricule());

        PasswordResetToken resetToken = new PasswordResetToken()
                .setToken(UUID.randomUUID().toString())
                .setAgent(agent)
                .setDateExpiration(LocalDateTime.now().plusHours(DUREE_VALIDITE_TOKEN_HEURES))
                .setUtilise(false);

        passwordResetTokenRepository.save(resetToken);

        String lien = frontendUrl + "/auth/reinitialiser-mot-de-passe?token=" + resetToken.getToken();

        emailService.envoyer(
                agent.getEmail(),
                "[SIGR] Réinitialisation de votre mot de passe",
                "Bonjour " + agent.getPrenoms() + ",\n\n"
                        + "Une demande de réinitialisation de mot de passe a été effectuée pour votre compte SIGR (matricule "
                        + agent.getMatricule() + ").\n\n"
                        + "Cliquez sur le lien suivant pour choisir un nouveau mot de passe (valable "
                        + DUREE_VALIDITE_TOKEN_HEURES + " heure) :\n"
                        + lien + "\n\n"
                        + "Si vous n'êtes pas à l'origine de cette demande, ignorez simplement cet email : "
                        + "votre mot de passe actuel reste inchangé."
        );
    }

    @Override
    public void reinitialiserMotDePasse(ResetPasswordRequest request) {

        PasswordResetToken resetToken = passwordResetTokenRepository.findByToken(request.getToken())
                .orElseThrow(() -> new RuntimeException("Lien de réinitialisation invalide ou expiré"));

        if (resetToken.isUtilise() || resetToken.getDateExpiration().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("Lien de réinitialisation invalide ou expiré");
        }

        Agent agent = resetToken.getAgent();
        agent.setPassword(passwordEncoder.encode(request.getNouveauMotDePasse()));
        agentRepository.save(agent);
        journal.enregistrerPar(TypeEvenementSecurite.MOT_DE_PASSE_REINITIALISE, agent.getMatricule(), agent.getMatricule(),
                "Réinitialisation par lien « mot de passe oublié »");

        resetToken.setUtilise(true);
        passwordResetTokenRepository.save(resetToken);
    }
}