package com.example.SIGR.services;

import com.example.SIGR.dto.request.CategorieRisqueRequest;
import com.example.SIGR.dto.response.CategorieRisqueResponse;
import com.example.SIGR.entity.CategorieRisque;
import com.example.SIGR.entity.Ministere;
import com.example.SIGR.entity.TypeRisque;
import com.example.SIGR.repository.CategorieRisqueRepository;
import com.example.SIGR.repository.MinistereRepository;
import com.example.SIGR.repository.RisqueRepository;
import com.example.SIGR.repository.UniteAdministrativeRepository;
import com.example.SIGR.security.SecurityUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Map;

/**
 * DGI (menu Formulation) : référentiel ouvert des catégories de risques.
 * Les 10 types historiques (TypeRisque) sont créés au démarrage comme
 * catégories communes, et chaque administration peut ajouter les siennes
 * (ex. « Incivisme fiscal » à la DGI).
 */
@Service
public class CategorieRisqueService {

    /** Libellés des catégories communes issues de l'ancien type de risque */
    public static final Map<TypeRisque, String> LIBELLES_TYPES = new java.util.EnumMap<>(Map.of(
            TypeRisque.STRATEGIQUE_PILOTAGE, "Stratégique / Pilotage",
            TypeRisque.OPERATIONNEL, "Opérationnel",
            TypeRisque.FINANCIER, "Financier",
            TypeRisque.RESSOURCES_HUMAINES, "Ressources humaines",
            TypeRisque.ETHIQUE_DEONTOLOGIE_FRAUDE, "Éthique / Déontologie / Fraude",
            TypeRisque.JURIDIQUE, "Juridique",
            TypeRisque.INFORMATIQUE, "Informatique",
            TypeRisque.IMAGE_REPUTATION, "Image / Réputation",
            TypeRisque.GESTION_CONNAISSANCE, "Gestion de la connaissance",
            TypeRisque.EXTERNE, "Externe"
    ));

    private final CategorieRisqueRepository repository;
    private final MinistereRepository ministereRepository;
    private final UniteAdministrativeRepository uniteRepository;
    private final RisqueRepository risqueRepository;
    private final JdbcTemplate jdbc;

    public CategorieRisqueService(CategorieRisqueRepository repository,
                                  MinistereRepository ministereRepository,
                                  UniteAdministrativeRepository uniteRepository,
                                  RisqueRepository risqueRepository,
                                  JdbcTemplate jdbc) {
        this.repository = repository;
        this.ministereRepository = ministereRepository;
        this.uniteRepository = uniteRepository;
        this.risqueRepository = risqueRepository;
        this.jdbc = jdbc;
    }

    // ================= LECTURE =================

    @Transactional(readOnly = true)
    public List<CategorieRisqueResponse> lister(boolean activesSeulement) {
        List<CategorieRisque> liste = estSuperAdmin()
                ? repository.findAllByOrderByLibelleAsc()
                : repository.findVisibles(SecurityUtils.getCurrentMinistereCode());
        return liste.stream()
                .filter(c -> !activesSeulement || c.getActif())
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategorieRisqueResponse obtenir(String code) {
        return toResponse(trouverVisible(code));
    }

    /** Catégorie utilisable par l'utilisateur courant pour un risque */
    @Transactional(readOnly = true)
    public CategorieRisque trouverPourRisque(String code) {
        CategorieRisque c = trouverVisible(code);
        if (!c.getActif()) {
            throw new RuntimeException("La catégorie « " + c.getLibelle() + " » est désactivée.");
        }
        return c;
    }

    // ================= ÉCRITURE =================

    @Transactional
    public CategorieRisqueResponse creer(CategorieRisqueRequest req) {
        String libelle = obligatoire(req.libelle, "Le libellé");
        String code = req.code != null && !req.code.isBlank()
                ? req.code.trim().toUpperCase()
                : genererCode(libelle);
        if (repository.existsByCode(code)) {
            throw new RuntimeException("Une catégorie de code " + code + " existe déjà.");
        }
        CategorieRisque c = new CategorieRisque()
                .setCode(code)
                .setLibelle(libelle)
                .setDescription(vide(req.description))
                .setActif(req.actif == null || req.actif)
                .setMinistere(ministereCible(req.codeMinistere));
        c.setUniteSuivi(uniteSuivi(req.codeUniteSuivi));
        verifierUnicite(c, null);
        return toResponse(repository.save(c));
    }

    @Transactional
    public CategorieRisqueResponse modifier(String code, CategorieRisqueRequest req) {
        CategorieRisque c = trouverVisible(code);
        verifierDroitModification(c);
        c.setLibelle(obligatoire(req.libelle, "Le libellé"))
                .setDescription(vide(req.description));
        if (req.actif != null) c.setActif(req.actif);
        if (estSuperAdmin()) c.setMinistere(ministereCible(req.codeMinistere));
        c.setUniteSuivi(uniteSuivi(req.codeUniteSuivi));
        verifierUnicite(c, c.getId());
        return toResponse(repository.save(c));
    }

    @Transactional
    public void supprimer(String code) {
        CategorieRisque c = trouverVisible(code);
        verifierDroitModification(c);
        long n = risqueRepository.countByCategorie_Code(code);
        if (n > 0) {
            throw new RuntimeException("Impossible de supprimer « " + c.getLibelle() + " » : " + n
                    + " risque(s) y sont rattachés. Désactivez-la plutôt.");
        }
        repository.delete(c);
    }

    // ================= INITIALISATION =================

    /**
     * Crée les catégories communes issues des 10 types historiques, puis
     * rattache à leur catégorie les risques qui n'en ont pas encore.
     */
    @Transactional
    public void initialiser() {
        LIBELLES_TYPES.forEach((type, libelle) -> {
            if (!repository.existsByCode(type.name())) {
                repository.save(new CategorieRisque().setCode(type.name()).setLibelle(libelle));
            }
        });
        jdbc.update("""
                UPDATE risque r SET id_categorie = c.id_categorie
                FROM categorie_risque c
                WHERE r.id_categorie IS NULL AND r.type_risque IS NOT NULL AND c.code = r.type_risque
                """);
    }

    // ================= OUTILS =================

    private CategorieRisque trouverVisible(String code) {
        CategorieRisque c = repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Catégorie de risques introuvable : " + code));
        if (!estSuperAdmin() && c.getMinistere() != null
                && !c.getMinistere().getCode().equals(SecurityUtils.getCurrentMinistereCode())) {
            throw new RuntimeException("Catégorie de risques introuvable : " + code);
        }
        return c;
    }

    /** Les catégories communes ne sont modifiables que par le super administrateur */
    private void verifierDroitModification(CategorieRisque c) {
        if (c.getMinistere() == null && !estSuperAdmin()) {
            throw new RuntimeException("Les catégories communes à tous les ministères ne peuvent être modifiées que par le super administrateur.");
        }
    }

    private void verifierUnicite(CategorieRisque c, String idExclu) {
        String codeMin = c.getMinistere() != null ? c.getMinistere().getCode() : null;
        boolean doublon = repository.findAll().stream()
                .filter(x -> idExclu == null || !x.getId().equals(idExclu))
                .filter(x -> x.getMinistere() == null || codeMin == null
                        || x.getMinistere().getCode().equals(codeMin))
                .anyMatch(x -> x.getLibelle().equalsIgnoreCase(c.getLibelle()));
        if (doublon) {
            throw new RuntimeException("Une catégorie « " + c.getLibelle() + " » existe déjà.");
        }
    }

    private Ministere ministereCible(String codeMinistere) {
        if (estSuperAdmin()) {
            if (codeMinistere == null || codeMinistere.isBlank()) return null;
            return ministereRepository.findByCode(codeMinistere)
                    .orElseThrow(() -> new RuntimeException("Ministère introuvable : " + codeMinistere));
        }
        String code = SecurityUtils.getCurrentMinistereCode();
        if (code == null) {
            throw new RuntimeException("Aucun ministère n'est rattaché à votre compte.");
        }
        return ministereRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Ministère introuvable : " + code));
    }

    private com.example.SIGR.entity.UniteAdministrative uniteSuivi(String code) {
        if (code == null || code.isBlank()) return null;
        return uniteRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Unité administrative introuvable : " + code));
    }

    private String genererCode(String libelle) {
        String base = Normalizer.normalize(libelle, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase()
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_|_$", "");
        if (base.length() > 40) base = base.substring(0, 40);
        String code = "CAT_" + base;
        String candidat = code;
        int i = 2;
        while (repository.existsByCode(candidat)) candidat = code + "_" + i++;
        return candidat;
    }

    private static String obligatoire(String v, String champ) {
        if (v == null || v.isBlank()) throw new RuntimeException(champ + " est obligatoire.");
        return v.trim();
    }

    private static String vide(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static boolean estSuperAdmin() {
        return SecurityUtils.hasAuthority("SUPER_ADMIN");
    }

    private CategorieRisqueResponse toResponse(CategorieRisque c) {
        return new CategorieRisqueResponse(
                c.getCode(), c.getLibelle(), c.getDescription(), c.getActif(),
                c.getMinistere() != null ? c.getMinistere().getCode() : null,
                c.getMinistere() != null ? c.getMinistere().getNom() : null,
                c.getUniteSuivi() != null ? c.getUniteSuivi().getCode() : null,
                c.getUniteSuivi() != null ? c.getUniteSuivi().getLibelle() : null,
                risqueRepository.countByCategorie_Code(c.getCode()));
    }
}
