package com.example.SIGR.services;

import com.example.SIGR.entity.ParametreSysteme;
import com.example.SIGR.repository.ParametreSystemeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Paramètres système réglables par l'administrateur (DGI, observations
 * transversales et menu Suivi). Chaque clé connue a une valeur par défaut,
 * une borne min/max, et est créée au démarrage si absente.
 */
@Service
public class ParametreSystemeService {

    /** Durée de validité d'un jeton de connexion, renouvelé tant que l'utilisateur est actif */
    public static final String SESSION_DUREE_JETON_MINUTES = "SESSION_DUREE_JETON_MINUTES";
    /** Inactivité avant déconnexion automatique */
    public static final String SESSION_INACTIVITE_MINUTES = "SESSION_INACTIVITE_MINUTES";
    /** Préavis affiché avant la déconnexion pour inactivité */
    public static final String SESSION_PREAVIS_MINUTES = "SESSION_PREAVIS_MINUTES";
    /** Nombre de jours avant l'échéance d'une action pour la première alerte */
    public static final String ALERTE_JOURS_AVANT_ECHEANCE = "ALERTE_JOURS_AVANT_ECHEANCE";
    /** Nombre de jours entre deux relances d'une action en retard */
    public static final String RELANCE_INTERVALLE_JOURS = "RELANCE_INTERVALLE_JOURS";
    /** Nombre de jours de retard au-delà duquel le supérieur hiérarchique est saisi */
    public static final String ESCALADE_JOURS_RETARD = "ESCALADE_JOURS_RETARD";
    /** Délai au-delà duquel une action attendue non faite déclenche une alerte */
    public static final String ALERTE_DELAI_HEURES = "ALERTE_DELAI_HEURES";

    /** Définition d'un paramètre connu */
    public record Definition(String cle, int defaut, int min, int max, String libelle, String description) {}

    public static final Map<String, Definition> DEFINITIONS = new LinkedHashMap<>();

    static {
        def(SESSION_DUREE_JETON_MINUTES, 60, 15, 720, "Durée d'un jeton de connexion (minutes)",
                "Le jeton est renouvelé automatiquement tant que l'utilisateur travaille.");
        def(SESSION_INACTIVITE_MINUTES, 30, 5, 480, "Déconnexion après inactivité (minutes)",
                "Durée sans aucune activité (clavier, souris) avant la déconnexion automatique.");
        def(SESSION_PREAVIS_MINUTES, 5, 1, 30, "Préavis avant déconnexion (minutes)",
                "Un avertissement avec possibilité de prolonger s'affiche ce délai avant la déconnexion.");
        def(ALERTE_JOURS_AVANT_ECHEANCE, 7, 1, 90, "Alerte avant échéance (jours)",
                "Le responsable d'une action est prévenu ce nombre de jours avant la date de fin.");
        def(RELANCE_INTERVALLE_JOURS, 7, 1, 60, "Intervalle des relances (jours)",
                "Une action en retard fait l'objet d'une relance à ce rythme.");
        def(ESCALADE_JOURS_RETARD, 15, 1, 180, "Escalade au supérieur (jours de retard)",
                "Au-delà de ce retard, le responsable de l'unité supérieure est également alerté.");
        def(ALERTE_DELAI_HEURES, 72, 1, 720, "Délai avant alerte (heures)",
                "Quand une action attendue n'est pas faite au-delà de ce délai (élément transmis non traité, élément à corriger, action en retard...), une alerte est envoyée à la personne qui doit agir.");
    }

    private static void def(String cle, int defaut, int min, int max, String libelle, String description) {
        DEFINITIONS.put(cle, new Definition(cle, defaut, min, max, libelle, description));
    }

    private final ParametreSystemeRepository repository;

    public ParametreSystemeService(ParametreSystemeRepository repository) {
        this.repository = repository;
    }

    /** Valeur entière d'un paramètre connu, bornée ; défaut si absent ou illisible */
    public int getInt(String cle) {
        Definition d = DEFINITIONS.get(cle);
        if (d == null) throw new IllegalArgumentException("Paramètre inconnu : " + cle);
        try {
            return repository.findById(cle)
                    .map(p -> Integer.parseInt(p.getValeur().trim()))
                    .map(v -> Math.max(d.min(), Math.min(d.max(), v)))
                    .orElse(d.defaut());
        } catch (RuntimeException e) {
            return d.defaut();
        }
    }

    @Transactional(readOnly = true)
    public List<ParametreSysteme> lister() {
        return repository.findAll().stream()
                .sorted(Comparator.comparingInt(p -> ordre(p.getCle())))
                .toList();
    }

    @Transactional
    public ParametreSysteme modifier(String cle, String valeur) {
        Definition d = DEFINITIONS.get(cle);
        if (d == null) throw new RuntimeException("Paramètre inconnu : " + cle);
        int v;
        try {
            v = Integer.parseInt(valeur == null ? "" : valeur.trim());
        } catch (NumberFormatException e) {
            throw new RuntimeException("La valeur de « " + d.libelle() + " » doit être un nombre entier.");
        }
        if (v < d.min() || v > d.max()) {
            throw new RuntimeException("La valeur de « " + d.libelle() + " » doit être comprise entre "
                    + d.min() + " et " + d.max() + ".");
        }
        ParametreSysteme p = repository.findById(cle)
                .orElseGet(() -> new ParametreSysteme(cle, String.valueOf(d.defaut()), d.libelle(), d.description()));
        p.setValeur(String.valueOf(v));
        ParametreSysteme saved = repository.save(p);
        verifierCoherenceSession();
        return saved;
    }

    /** Le préavis doit rester inférieur au délai d'inactivité */
    private void verifierCoherenceSession() {
        if (getInt(SESSION_PREAVIS_MINUTES) >= getInt(SESSION_INACTIVITE_MINUTES)) {
            throw new RuntimeException("Le préavis doit être inférieur au délai de déconnexion après inactivité.");
        }
    }

    /** Crée au démarrage les paramètres absents avec leur valeur par défaut */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void initialiser() {
        DEFINITIONS.values().forEach(d -> {
            if (!repository.existsById(d.cle())) {
                repository.save(new ParametreSysteme(d.cle(), String.valueOf(d.defaut()), d.libelle(), d.description()));
            }
        });
    }

    public Definition definition(String cle) {
        return DEFINITIONS.get(cle);
    }

    private int ordre(String cle) {
        int i = 0;
        for (String k : DEFINITIONS.keySet()) {
            if (k.equals(cle)) return i;
            i++;
        }
        return i;
    }
}
