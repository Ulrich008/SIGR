package com.example.SIGR.services;

import com.example.SIGR.dto.response.PreuveIndicateurResponse;
import com.example.SIGR.entity.Agent;
import com.example.SIGR.entity.IndicateurPerformance;
import com.example.SIGR.entity.PreuveIndicateur;
import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.IndicateurPerformanceRepository;
import com.example.SIGR.repository.PreuveIndicateurRepository;
import com.example.SIGR.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Preuves de mise en œuvre des actions, rattachées aux indicateurs
 * (observation IGF 1.4).
 *
 * L'indicateur est toujours résolu via findByCode (requête JPQL), ce qui
 * applique les filtres Hibernate ministère / unité administrative activés
 * par MinistereInterceptor : un agent ne peut ni lister, ni télécharger,
 * ni déposer de preuve sur un indicateur hors de son périmètre.
 */
@Service
@Transactional
public class PreuveIndicateurServiceImpl implements PreuveIndicateurService {

    /** 5 Mo, aligné sur spring.servlet.multipart.max-file-size */
    private static final long TAILLE_MAX = 5L * 1024 * 1024;

    /** Extensions autorisées et type MIME servi au téléchargement */
    private static final Map<String, String> TYPES_AUTORISES = Map.of(
            "pdf", "application/pdf",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "doc", "application/msword",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xls", "application/vnd.ms-excel",
            "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final PreuveIndicateurRepository preuveRepository;
    private final IndicateurPerformanceRepository indicateurRepository;
    private final AgentRepository agentRepository;

    public PreuveIndicateurServiceImpl(
            PreuveIndicateurRepository preuveRepository,
            IndicateurPerformanceRepository indicateurRepository,
            AgentRepository agentRepository
    ) {
        this.preuveRepository = preuveRepository;
        this.indicateurRepository = indicateurRepository;
        this.agentRepository = agentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<com.example.SIGR.dto.response.PreuveIndicateurDetailResponse> listerTout(String codePlan, String codeAction) {
        // findAll est restreint au ministère / à l'unité de l'utilisateur
        // par les filtres Hibernate : on ne voit que les preuves de ses indicateurs.
        List<IndicateurPerformance> indicateurs = indicateurRepository.findAll().stream()
                .filter(i -> codeAction == null || codeAction.isBlank()
                        || (i.getAction() != null && codeAction.equals(i.getAction().getCode())))
                .filter(i -> codePlan == null || codePlan.isBlank()
                        || (i.getPlanMitigation() != null && codePlan.equals(i.getPlanMitigation().getCode()))
                        || (i.getAction() != null && i.getAction().getPlanMitigation() != null
                            && codePlan.equals(i.getAction().getPlanMitigation().getCode())))
                .toList();
        if (indicateurs.isEmpty()) return List.of();
        return preuveRepository.listerAvecContexte(indicateurs);
    }

    @Override
    public List<PreuveIndicateurResponse> lister(String codeIndicateur) {
        return preuveRepository.listerMetadonnees(indicateur(codeIndicateur));
    }

    @Override
    public PreuveIndicateurResponse deposer(String codeIndicateur, MultipartFile fichier, String description) {

        IndicateurPerformance indicateur = indicateur(codeIndicateur);

        if (fichier == null || fichier.isEmpty()) {
            throw new IllegalArgumentException("Aucun fichier reçu");
        }
        if (fichier.getSize() > TAILLE_MAX) {
            throw new IllegalArgumentException("Le fichier dépasse la taille maximale de 5 Mo");
        }

        String nomFichier = nettoyerNomFichier(fichier.getOriginalFilename());
        String extension = extension(nomFichier);
        String typeMime = TYPES_AUTORISES.get(extension);
        if (typeMime == null) {
            throw new IllegalArgumentException(
                    "Type de fichier non autorisé. Formats acceptés : PDF, PNG, JPG, Word, Excel"
            );
        }

        if (description != null && description.length() > 500) {
            throw new IllegalArgumentException("La description ne peut pas dépasser 500 caractères");
        }

        byte[] contenu;
        try {
            contenu = fichier.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Lecture du fichier impossible");
        }

        Agent deposant = SecurityUtils.getCurrentUser() == null ? null
                : agentRepository.findByMatricule(SecurityUtils.getCurrentUser()).orElse(null);

        PreuveIndicateur preuve = preuveRepository.save(new PreuveIndicateur()
                .setIndicateur(indicateur)
                .setNomFichier(nomFichier)
                .setTypeMime(typeMime)
                .setTaille((long) contenu.length)
                .setDescription(description == null || description.isBlank() ? null : description.trim())
                .setContenu(contenu)
                .setDateDepot(LocalDateTime.now())
                .setDeposePar(deposant));

        return new PreuveIndicateurResponse(
                preuve.getId(),
                preuve.getNomFichier(),
                preuve.getTypeMime(),
                preuve.getTaille(),
                preuve.getDescription(),
                preuve.getDateDepot(),
                deposant != null ? deposant.getMatricule() : null,
                deposant != null ? (deposant.getNom() + " " + deposant.getPrenoms()).trim() : null
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PreuveIndicateur telecharger(String codeIndicateur, String idPreuve) {
        return preuve(codeIndicateur, idPreuve);
    }

    @Override
    public void supprimer(String codeIndicateur, String idPreuve) {
        preuveRepository.delete(preuve(codeIndicateur, idPreuve));
    }

    // ================= OUTILS =================

    private IndicateurPerformance indicateur(String code) {
        return indicateurRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("KPI introuvable : " + code));
    }

    private PreuveIndicateur preuve(String codeIndicateur, String idPreuve) {
        return preuveRepository.findByIdAndIndicateur(idPreuve, indicateur(codeIndicateur))
                .orElseThrow(() -> new RuntimeException("Preuve introuvable : " + idPreuve));
    }

    /** Ne garde que le nom de base (sans chemin) et retire les caractères de contrôle */
    private String nettoyerNomFichier(String original) {
        String nom = original == null ? "" : original;
        nom = nom.substring(Math.max(nom.lastIndexOf('/'), nom.lastIndexOf('\\')) + 1);
        nom = nom.replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (nom.isEmpty()) {
            throw new IllegalArgumentException("Nom de fichier invalide");
        }
        return nom.length() > 255 ? nom.substring(nom.length() - 255) : nom;
    }

    private String extension(String nomFichier) {
        int point = nomFichier.lastIndexOf('.');
        return point < 0 ? "" : nomFichier.substring(point + 1).toLowerCase(Locale.ROOT);
    }
}
