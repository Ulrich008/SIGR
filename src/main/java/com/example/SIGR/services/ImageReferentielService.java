package com.example.SIGR.services;

import com.example.SIGR.entity.Agent;
import com.example.SIGR.entity.ImageReferentiel;
import com.example.SIGR.entity.ImageReferentiel.Type;
import com.example.SIGR.entity.TypeEvenementSecurite;
import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.ImageReferentielRepository;
import com.example.SIGR.repository.MinistereRepository;
import com.example.SIGR.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Logos des ministères et photos des agents (graphe de l'organisation).
 *
 * - Formats acceptés : PNG ou JPEG, 3 Mo au plus ; l'image est réduite à
 *   256 px de côté (logo en PNG pour garder la transparence, photo en JPEG).
 * - Logo : géré par l'administrateur ; visible de tout utilisateur connecté.
 * - Photo : gérée par l'administrateur (dans son périmètre) ou par l'agent
 *   lui-même ; visible seulement pour les agents du périmètre de
 *   l'utilisateur (filtre ministère). Chaque changement est journalisé
 *   (données personnelles, DGI point 8).
 */
@Service
public class ImageReferentielService {

    private static final long TAILLE_MAX = 3L * 1024 * 1024;
    private static final int COTE_MAX = 256;

    private final ImageReferentielRepository repository;
    private final MinistereRepository ministereRepository;
    private final AgentRepository agentRepository;
    private final JournalSecuriteService journal;

    public ImageReferentielService(ImageReferentielRepository repository, MinistereRepository ministereRepository,
                                   AgentRepository agentRepository, JournalSecuriteService journal) {
        this.repository = repository;
        this.ministereRepository = ministereRepository;
        this.agentRepository = agentRepository;
        this.journal = journal;
    }

    // ================= LECTURE =================

    @Transactional(readOnly = true)
    public List<String> listerCles(Type type) {
        List<String> cles = repository.listerCles(type);
        if (type == Type.LOGO_MINISTERE) return cles;
        // Photos : seulement les agents visibles (filtre ministère actif sur la session)
        Set<String> visibles = new HashSet<>();
        agentRepository.findAll().forEach(a -> visibles.add(a.getMatricule()));
        return cles.stream().filter(visibles::contains).toList();
    }

    @Transactional(readOnly = true)
    public ImageReferentiel lire(Type type, String cle) {
        if (type == Type.PHOTO_AGENT) agentVisible(cle);
        return repository.findByTypeAndCle(type, cle)
                .orElseThrow(() -> new RuntimeException("Aucune image pour " + cle));
    }

    // ================= ÉCRITURE =================

    @Transactional
    public void enregistrer(Type type, String cle, MultipartFile fichier) {
        verifierDroitEcriture(type, cle);
        if (fichier == null || fichier.isEmpty()) throw new RuntimeException("Aucun fichier reçu");
        if (fichier.getSize() > TAILLE_MAX) throw new RuntimeException("L'image dépasse la taille maximale de 3 Mo");

        BufferedImage source;
        try {
            source = ImageIO.read(new ByteArrayInputStream(fichier.getBytes()));
        } catch (IOException e) {
            throw new RuntimeException("Image illisible");
        }
        if (source == null) throw new RuntimeException("Format non pris en charge : utilisez une image PNG ou JPEG");

        boolean logo = type == Type.LOGO_MINISTERE;
        byte[] contenu = reduire(source, logo ? "png" : "jpg");

        ImageReferentiel image = repository.findByTypeAndCle(type, cle).orElseGet(ImageReferentiel::new);
        image.setType(type).setCle(cle)
                .setTypeMime(logo ? "image/png" : "image/jpeg")
                .setContenu(contenu)
                .setModifieLe(LocalDateTime.now())
                .setModifiePar(SecurityUtils.getCurrentUser());
        repository.save(image);

        if (!logo) journal.enregistrer(TypeEvenementSecurite.DONNEES_PERSONNELLES_MODIFIEES, cle, "Photo de l'agent mise à jour");
    }

    @Transactional
    public void supprimer(Type type, String cle) {
        verifierDroitEcriture(type, cle);
        repository.deleteByTypeAndCle(type, cle);
        if (type == Type.PHOTO_AGENT) journal.enregistrer(TypeEvenementSecurite.DONNEES_PERSONNELLES_MODIFIEES, cle, "Photo de l'agent supprimée");
    }

    // ================= OUTILS =================

    private void verifierDroitEcriture(Type type, String cle) {
        if (type == Type.LOGO_MINISTERE) {
            if (!SecurityUtils.hasAuthority("ADMIN") && !SecurityUtils.hasAuthority("SUPER_ADMIN")) {
                throw new RuntimeException("Seul un administrateur peut modifier le logo d'un ministère");
            }
            ministereRepository.findByCode(cle).orElseThrow(() -> new RuntimeException("Ministère introuvable : " + cle));
            return;
        }
        boolean soiMeme = cle.equals(SecurityUtils.getCurrentUser());
        boolean admin = SecurityUtils.hasAuthority("ADMIN") || SecurityUtils.hasAuthority("SUPER_ADMIN");
        if (!soiMeme && !admin) throw new RuntimeException("Vous ne pouvez modifier que votre propre photo");
        if (!soiMeme) agentVisible(cle); // l'administrateur reste limité à son ministère
    }

    private Agent agentVisible(String matricule) {
        return agentRepository.findByMatricule(matricule)
                .orElseThrow(() -> new RuntimeException("Agent introuvable : " + matricule));
    }

    /** Réduit l'image à COTE_MAX px de côté au plus et la réencode */
    private byte[] reduire(BufferedImage source, String format) {
        int l = source.getWidth(), h = source.getHeight();
        double echelle = Math.min(1.0, (double) COTE_MAX / Math.max(l, h));
        int nl = Math.max(1, (int) Math.round(l * echelle)), nh = Math.max(1, (int) Math.round(h * echelle));
        boolean png = "png".equals(format);
        BufferedImage cible = new BufferedImage(nl, nh, png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = cible.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        if (!png) { g.setColor(Color.WHITE); g.fillRect(0, 0, nl, nh); }
        g.drawImage(source, 0, 0, nl, nh, null);
        g.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(cible, png ? "png" : "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Impossible de traiter l'image");
        }
    }
}
