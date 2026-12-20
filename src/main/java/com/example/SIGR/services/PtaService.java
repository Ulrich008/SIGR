package com.example.SIGR.services;

import com.example.SIGR.dto.response.PtaPerimetreResponse;
import com.example.SIGR.dto.response.PtaResponse;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.*;
import com.example.SIGR.security.SecurityUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Plan de Travail Annuel relatif aux risques (observation INStaD n° 7),
 * construit à partir des actions de mitigation selon le canevas :
 * UA → processus (finalité) → risque → actions, avec montant, période,
 * poids, taux prévus par trimestre, UA responsable, indicateurs, PPG,
 * mode d'exécution et commentaires sur les écarts.
 *
 * Une action figure au PTAR d'une année si sa période d'exécution touche
 * cette année ; les actions annulées n'y figurent pas.
 *
 * Seuls les risques élevés (rang de priorité 3) et moyens (rang 2) d'après
 * leur dernière évaluation y figurent, les élevés en premier ; les risques
 * acceptables (rang 1) et ceux non encore évalués sont écartés pour le
 * moment. Le filtrage est automatique : aucun choix n'est demandé.
 *
 * Tous les profils peuvent générer un PTAR, sur leur périmètre : tous les
 * ministères pour le super admin, son ministère pour les autres, sa seule
 * UA pour un correspondant risque.
 */
@Service
public class PtaService {

    private final MinistereRepository ministereRepository;
    private final UniteAdministrativeRepository uniteRepository;
    private final RisqueRepository risqueRepository;
    private final ActionRepository actionRepository;
    private final IndicateurPerformanceRepository indicateurRepository;
    private final EvaluationRepository evaluationRepository;

    /** Rangs de priorité retenus au PTAR : 3 = élevé / critique, 2 = moyen */
    private static final Set<Integer> RANGS_PTA = Set.of(3, 2);

    public PtaService(MinistereRepository ministereRepository,
                      UniteAdministrativeRepository uniteRepository,
                      RisqueRepository risqueRepository,
                      ActionRepository actionRepository,
                      IndicateurPerformanceRepository indicateurRepository,
                      EvaluationRepository evaluationRepository) {
        this.ministereRepository = ministereRepository;
        this.uniteRepository = uniteRepository;
        this.risqueRepository = risqueRepository;
        this.actionRepository = actionRepository;
        this.indicateurRepository = indicateurRepository;
        this.evaluationRepository = evaluationRepository;
    }

    // ================= PÉRIMÈTRE =================

    @Transactional(readOnly = true)
    public List<PtaPerimetreResponse> perimetre() {
        boolean superAdmin = SecurityUtils.isSuperAdmin();
        String ministereCourant = SecurityUtils.getCurrentMinistereCode();
        String uniteCourante = SecurityUtils.hasAuthority("CORRESPONDANT_RISQUE") ? SecurityUtils.getCurrentCodeUnite() : null;
        if (!superAdmin && ministereCourant == null) return List.of();

        Map<String, List<UniteAdministrative>> unitesParMinistere = uniteRepository.findAll().stream()
                .filter(u -> u.getMinistere() != null)
                .filter(u -> superAdmin || u.getMinistere().getCode().equals(ministereCourant))
                .filter(u -> uniteCourante == null || u.getCode().equals(uniteCourante))
                .collect(Collectors.groupingBy(u -> u.getMinistere().getCode()));

        return ministereRepository.findAll().stream()
                .filter(m -> superAdmin || m.getCode().equals(ministereCourant))
                .sorted(Comparator.comparing(m -> Objects.toString(m.getSigle(), m.getCode()), String.CASE_INSENSITIVE_ORDER))
                .map(m -> new PtaPerimetreResponse(m.getCode(), m.getSigle(), m.getNom(),
                        unitesParMinistere.getOrDefault(m.getCode(), List.of()).stream()
                                .sorted(Comparator.comparing(u -> Objects.toString(u.getLibelle(), ""), String.CASE_INSENSITIVE_ORDER))
                                .map(u -> new PtaPerimetreResponse.Unite(u.getCode(), trim(u.getLibelle())))
                                .toList()))
                .toList();
    }

    // ================= CONSTRUCTION =================

    @Transactional(readOnly = true)
    public PtaResponse construire(String codeMinistere, String codeUnite, Integer anneeDemandee) {
        if (codeMinistere == null || codeMinistere.isBlank()) {
            throw new RuntimeException("Choisissez un ministère.");
        }
        String unite = codeUnite == null || codeUnite.isBlank() ? null : codeUnite.trim();
        verifierPerimetre(codeMinistere, unite);
        if (SecurityUtils.hasAuthority("CORRESPONDANT_RISQUE") && !SecurityUtils.isSuperAdmin()) {
            unite = SecurityUtils.getCurrentCodeUnite();
        }
        final String uniteRetenue = unite;
        int annee = anneeDemandee != null ? anneeDemandee : LocalDate.now().getYear();
        LocalDate debutAnnee = LocalDate.of(annee, 1, 1);
        LocalDate finAnnee = LocalDate.of(annee, 12, 31);

        Ministere ministere = ministereRepository.findByCode(codeMinistere)
                .orElseThrow(() -> new RuntimeException("Ministère introuvable : " + codeMinistere));

        List<Risque> risques = risqueRepository.findByProcessus_Unite_Ministere_Code(codeMinistere).stream()
                .filter(r -> r.getProcessus() != null && r.getProcessus().getUnite() != null)
                .filter(r -> uniteRetenue == null || r.getProcessus().getUnite().getCode().equals(uniteRetenue))
                .toList();

        // Niveau de chaque risque : rang de priorité de sa dernière évaluation
        Map<String, Integer> rangs = new HashMap<>();
        if (!risques.isEmpty()) {
            evaluationRepository.findDernieresParCodesRisques(risques.stream().map(Risque::getCode).toList())
                    .forEach(e -> { if (e.getRangPriorite() != null) rangs.put(e.getRisque().getCode(), e.getRangPriorite()); });
        }
        // Élevés et moyens seulement ; acceptables et non évalués écartés
        Map<String, Risque> risqueParCode = risques.stream()
                .filter(r -> rangs.containsKey(r.getCode()) && RANGS_PTA.contains(rangs.get(r.getCode())))
                .collect(Collectors.toMap(Risque::getCode, r -> r, (a, b) -> a));
        int exclus = (int) risques.stream().map(Risque::getCode).distinct().count() - risqueParCode.size();

        List<Action> toutes = risqueParCode.isEmpty() ? List.of() : actionRepository.findByCodeRisqueIn(risqueParCode.keySet());
        List<Action> actives = toutes.stream().filter(a -> a.getStatut() != StatutAction.ANNULEE).toList();
        Map<String, Long> nombres = actives.stream().collect(Collectors.groupingBy(Action::getCodeRisque, Collectors.counting()));

        // Actions du PTAR : période d'exécution touchant l'année
        List<Action> duPta = actives.stream()
                .filter(a -> (a.getDateDebut() == null || !a.getDateDebut().isAfter(finAnnee))
                        && (a.getDateFin() == null || !a.getDateFin().isBefore(debutAnnee)))
                .toList();

        // Risques élevés d'abord, puis moyens
        Comparator<Risque> parNiveau = Comparator
                .comparing((Risque r) -> rangs.getOrDefault(r.getCode(), 0), Comparator.reverseOrder())
                .thenComparing(Risque::getCode);

        Map<String, List<String>> indicateurs = duPta.isEmpty() ? Map.of()
                : indicateurRepository.findByAction_CodeIn(duPta.stream().map(Action::getCode).toList()).stream()
                .filter(i -> i.getAction() != null)
                .sorted(Comparator.comparing(IndicateurPerformance::getCode))
                .collect(Collectors.groupingBy(i -> i.getAction().getCode(),
                        Collectors.mapping(IndicateurPerformance::getLibelle, Collectors.toList())));

        // Regroupement UA → processus → risque
        Map<UniteAdministrative, Map<Processus, Map<Risque, List<Action>>>> arbre = new TreeMap<>(
                Comparator.comparing((UniteAdministrative u) -> Objects.toString(u.getLibelle(), "").trim(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(UniteAdministrative::getCode));
        for (Action a : duPta) {
            Risque r = risqueParCode.get(a.getCodeRisque());
            Processus p = r.getProcessus();
            arbre.computeIfAbsent(p.getUnite(), k -> new TreeMap<>(Comparator.comparing(Processus::getCode)))
                    // Dans chaque processus : risques élevés d'abord, puis moyens
                    .computeIfAbsent(p, k -> new TreeMap<>(parNiveau))
                    .computeIfAbsent(r, k -> new ArrayList<>())
                    .add(a);
        }

        BigDecimal total = BigDecimal.ZERO;
        List<PtaResponse.Unite> unites = new ArrayList<>();
        for (var eu : arbre.entrySet()) {
            List<PtaResponse.Processus> processus = new ArrayList<>();
            for (var ep : eu.getValue().entrySet()) {
                Processus p = ep.getKey();
                List<PtaResponse.Risque> lignesRisques = new ArrayList<>();
                int rang = 0;
                for (var er : ep.getValue().entrySet()) {
                    Risque r = er.getKey();
                    ModeCalculMaitrise mode = r.getModePoidsActions();
                    double somme = actives.stream().filter(a -> r.getCode().equals(a.getCodeRisque()))
                            .map(a -> ActionServiceImpl.poidsEffectif(a, mode, nombres))
                            .filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum();
                    somme = Math.round(somme * 100) / 100.0;
                    // Pondéré : chaque action active a un poids et leur somme vaut 100
                    boolean toutesPonderees = actives.stream().filter(a -> r.getCode().equals(a.getCodeRisque()))
                            .allMatch(a -> a.getPoids() != null);
                    List<PtaResponse.Action> lignes = new ArrayList<>();
                    for (Action a : er.getValue().stream().sorted(Comparator.comparing(Action::getCode)).toList()) {
                        BigDecimal montant = milliers(a.getCoutEstimatif());
                        if (montant != null) total = total.add(montant);
                        lignes.add(ligne(a, mode, nombres, montant, indicateurs.getOrDefault(a.getCode(), List.of())));
                    }
                    Integer niveau = rangs.get(r.getCode());
                    lignesRisques.add(new PtaResponse.Risque(p.getCode() + "." + (++rang), r.getCode(), trim(r.getLibelle()),
                            niveau, PtaResponse.libelleNiveau(niveau), mode, somme, mode != ModeCalculMaitrise.PONDERE || (toutesPonderees && Math.abs(somme - 100) < 0.01), lignes));
                }
                processus.add(new PtaResponse.Processus(p.getCode(), trim(p.getLibelle()), trim(p.getFinalite()), lignesRisques));
            }
            unites.add(new PtaResponse.Unite(eu.getKey().getCode(), trim(eu.getKey().getLibelle()), processus));
        }

        return new PtaResponse(annee, ministere.getCode(), ministere.getSigle(), ministere.getNom(), uniteRetenue,
                unites, total.stripTrailingZeros(), duPta.size(), exclus);
    }

    private PtaResponse.Action ligne(Action a, ModeCalculMaitrise mode, Map<String, Long> nombres,
                                     BigDecimal montant, List<String> indicateurs) {
        Agent resp = a.getResponsable();
        UniteAdministrative uaResp = resp != null ? resp.getUnite() : null;
        EtatPerformance etat = a.getEtatPerformance();
        return new PtaResponse.Action(
                a.getCode(),
                String.join(" ; ", a.getLibelles()),
                // Code budget de l'action ; à défaut, sa ligne budgétaire (actions antérieures)
                a.getCodeBudget() != null ? a.getCodeBudget() : a.getLigneBudgetaire(),
                montant,
                a.getDateDebut(),
                a.getDateFin(),
                ActionServiceImpl.poidsEffectif(a, mode, nombres),
                a.getTauxPrevuT1(), a.getTauxPrevuT2(), a.getTauxPrevuT3(), a.getTauxPrevuT4(),
                uaResp != null ? trim(uaResp.getLibelle()) : null,
                resp != null ? (Objects.toString(resp.getPrenoms(), "") + " " + Objects.toString(resp.getNom(), "")).trim() : null,
                indicateurs,
                a.getValeurPrevue() > 0 ? a.getValeurPrevue() : null,
                a.getValeurRealisee(),
                a.getPpg(),
                etat,
                etat != null ? etat.getLibelle() : null,
                a.getModeExecution() != null ? a.getModeExecution().getLibelle() : null,
                a.getCommentaireEcart()
        );
    }

    /** Le super admin choisit librement ; les autres restent dans leur ministère (et UA pour un correspondant) */
    private static void verifierPerimetre(String codeMinistere, String codeUnite) {
        if (SecurityUtils.isSuperAdmin()) return;
        if (!codeMinistere.equals(SecurityUtils.getCurrentMinistereCode())) {
            throw new AccessDeniedException("Vous ne pouvez générer que le PTAR de votre ministère.");
        }
        if (SecurityUtils.hasAuthority("CORRESPONDANT_RISQUE") && codeUnite != null
                && !codeUnite.equals(SecurityUtils.getCurrentCodeUnite())) {
            throw new AccessDeniedException("Vous ne pouvez générer que le PTAR de votre unité administrative.");
        }
    }

    private static BigDecimal milliers(BigDecimal fcfa) {
        if (fcfa == null || fcfa.signum() == 0) return null;
        return fcfa.divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    private static String trim(String v) {
        return v == null ? null : v.trim();
    }
}
