package com.example.SIGR.services;

import com.example.SIGR.dto.request.ActionRequest;
import com.example.SIGR.dto.response.ActionResponse;
import com.example.SIGR.entity.Action;
import com.example.SIGR.entity.Agent;
import com.example.SIGR.entity.PlanMitigation;
import com.example.SIGR.repository.ActionRepository;
import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.PlanMitigationRepository;
import com.example.SIGR.repository.RisqueRepository;
import com.example.SIGR.entity.Risque;
import com.example.SIGR.dto.response.PonderationActionsResponse;
import com.example.SIGR.entity.ModeCalculMaitrise;
import com.example.SIGR.entity.StatutAction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ActionServiceImpl implements ActionService {

    private final ActionRepository actionRepository;
    private final PlanMitigationRepository planMitigationRepository;
    private final AgentRepository agentRepository;
    private final PlanMitigationService planMitigationService;
    private final RisqueRepository risqueRepository;

    public ActionServiceImpl(
            ActionRepository actionRepository,
            PlanMitigationRepository planMitigationRepository,
            AgentRepository agentRepository,
            PlanMitigationService planMitigationService,
            RisqueRepository risqueRepository
    ) {
        this.risqueRepository = risqueRepository;
        this.actionRepository = actionRepository;
        this.planMitigationRepository = planMitigationRepository;
        this.agentRepository = agentRepository;
        this.planMitigationService = planMitigationService;
    }

    // ================= CREATE =================
    @Override
    @Transactional
    public ActionResponse create(ActionRequest request) {

        if (request.getDateFin().isBefore(request.getDateDebut())) {
            throw new RuntimeException("Date de fin invalide");
        }
        validerTauxPrevus(request);

        // Le plan est facultatif : il est normalement généré ensuite à partir
        // des actions choisies (Plans de mitigation › Générer un plan).
        PlanMitigation plan = planFacultatif(request.getCodePlan());

        Risque risque = risqueRepository.findByCode(request.getCodeRisque())
                .orElseThrow(() -> new RuntimeException("Risque introuvable : " + request.getCodeRisque()));

        Agent responsable = agentRepository.findByMatricule(request.getMatriculeResponsable())
                .orElseThrow(() -> new RuntimeException("Agent introuvable : " + request.getMatriculeResponsable()));

        // IGF 2.3 : ajouter une action modifie la planification du plan
        planMitigationService.preparerModificationPlanification(plan);

        // ================= GENERATION CODE AUTO =================
        // Format : A_R_<sigleUA><séquence sur 3 chiffres>, séquence propre à
        // l'UA du risque traité par l'action.
        String sigleUnite = risque.getProcessus().getUnite().getCode();
        long count = actionRepository.countByCodeStartingWith("A_R_" + sigleUnite) + 1;

        String code = "A_R_" + sigleUnite + String.format("%03d", count);

        while (actionRepository.existsByCode(code)) {
            count++;
            code = "A_R_" + sigleUnite + String.format("%03d", count);
        }

        Action action = new Action()
                .setCode(code)
                .setLibelles(request.getLibelles())
                .setCodeRisque(request.getCodeRisque())
                .setBonnePratique(request.getBonnePratique())
                .setDateDebut(request.getDateDebut())
                .setDateFin(request.getDateFin())
                .setStatut(request.getStatut())
                .setCoutEstimatif(request.getCoutEstimatif())
                .setCodeBudget(videVersNull(request.getCodeBudget()))
                .setSourceFinancement(videVersNull(request.getSourceFinancement()))
                .setLigneBudgetaire(videVersNull(request.getLigneBudgetaire()))
                .setInscritPta(request.getInscritPta())
                .setPlanMitigation(plan)
                .setResponsable(responsable);
        appliquerProgrammation(action, request);

        Action saved = actionRepository.save(action);
        appliquerPonderation(risque, saved, request);
        if (plan != null) {
            planMitigationService.recalculerStatut(plan.getCode());
        }

        return toResponse(saved);
    }

    /** Plan indiqué dans la requête ; null si aucun */
    private PlanMitigation planFacultatif(String codePlan) {
        if (codePlan == null || codePlan.isBlank()) return null;
        return planMitigationRepository.findByCode(codePlan)
                .orElseThrow(() -> new RuntimeException("Plan introuvable : " + codePlan));
    }

    // ================= GET BY CODE =================
    @Override
    public ActionResponse getByCode(String code) {

        Action action = actionRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Action introuvable : " + code));

        return toResponse(action);
    }

    /** Une action : contexte de pondération lu pour son seul risque */
    private ActionResponse toResponse(Action action) {
        List<Action> memeRisque = action.getCodeRisque() == null ? List.of(action) : actionRepository.findByCodeRisque(action.getCodeRisque());
        java.util.Map<String, Risque> risques = new java.util.HashMap<>();
        if (action.getCodeRisque() != null) {
            risqueRepository.findByCode(action.getCodeRisque()).ifPresent(r -> risques.put(r.getCode(), r));
        }
        return toResponse(action, risques, compterActionsActives(memeRisque));
    }

    /** Nombre d'actions non annulées par risque (poids linéaire = 100 / n) */
    private static java.util.Map<String, Long> compterActionsActives(List<Action> actions) {
        return actions.stream()
                .filter(a -> a.getCodeRisque() != null && a.getStatut() != StatutAction.ANNULEE)
                .collect(Collectors.groupingBy(Action::getCodeRisque, Collectors.counting()));
    }

    // ================= GET ALL =================
    @Override
    public List<ActionResponse> getAll() {

        List<Action> actions = actionRepository.findAll();
        java.util.Map<String, Risque> risques = risqueRepository.findByCodeIn(
                        actions.stream().map(Action::getCodeRisque).filter(java.util.Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Risque::getCode, r -> r, (a, b) -> a));
        java.util.Map<String, Long> nombres = compterActionsActives(actions);
        return actions.stream()
                .map(a -> toResponse(a, risques, nombres))
                .collect(Collectors.toList());
    }

    // ================= UPDATE BY CODE =================
    @Override
    @Transactional
    public ActionResponse update(String code, ActionRequest request) {

        Action action = actionRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Action introuvable : " + code));

        if (request.getDateFin().isBefore(request.getDateDebut())) {
            throw new RuntimeException("Date de fin invalide");
        }
        validerTauxPrevus(request);
        Risque risque = risqueRepository.findByCode(request.getCodeRisque())
                .orElseThrow(() -> new RuntimeException("Risque introuvable : " + request.getCodeRisque()));

        String ancienCodePlan = action.getPlanMitigation() != null
                ? action.getPlanMitigation().getCode()
                : null;

        // Sans plan dans la requête, l'action garde son plan actuel : le
        // rattachement se gère depuis la génération du plan.
        PlanMitigation plan = request.getCodePlan() == null || request.getCodePlan().isBlank()
                ? action.getPlanMitigation()
                : planFacultatif(request.getCodePlan());

        Agent responsable = agentRepository.findByMatricule(request.getMatriculeResponsable())
                .orElseThrow(() -> new RuntimeException("Agent introuvable : " + request.getMatriculeResponsable()));

        // IGF 2.3 : seule la planification (libellé, délais, coût,
        // responsable, plan...) est soumise au circuit ; le suivi
        // d'exécution (statut, inscription au PTAR) reste toujours possible.
        if (planificationModifiee(action, request, plan, responsable)) {
            planMitigationService.preparerModificationPlanification(action.getPlanMitigation());
            if (plan != null && (action.getPlanMitigation() == null || !action.getPlanMitigation().getCode().equals(plan.getCode()))) {
                planMitigationService.preparerModificationPlanification(plan);
            }
        }

        action.setLibelles(request.getLibelles())
                .setCodeRisque(request.getCodeRisque())
                .setBonnePratique(request.getBonnePratique())
                .setDateDebut(request.getDateDebut())
                .setDateFin(request.getDateFin())
                .setStatut(request.getStatut())
                .setCoutEstimatif(request.getCoutEstimatif())
                .setCodeBudget(videVersNull(request.getCodeBudget()))
                .setSourceFinancement(videVersNull(request.getSourceFinancement()))
                .setLigneBudgetaire(videVersNull(request.getLigneBudgetaire()))
                .setInscritPta(request.getInscritPta())
                .setPlanMitigation(plan)
                .setResponsable(responsable);
        appliquerProgrammation(action, request);

        Action saved = actionRepository.save(action);
        appliquerPonderation(risque, saved, request);

        if (plan != null) {
            planMitigationService.recalculerStatut(plan.getCode());
        }
        if (ancienCodePlan != null && (plan == null || !ancienCodePlan.equals(plan.getCode()))) {
            planMitigationService.recalculerStatut(ancienCodePlan);
        }

        return toResponse(saved);
    }

    // ================= DELETE BY CODE =================
    @Override
    public void delete(String code) {

        Action action = actionRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Action introuvable : " + code));

        String codePlan = action.getPlanMitigation() != null
                ? action.getPlanMitigation().getCode()
                : null;

        planMitigationService.preparerModificationPlanification(action.getPlanMitigation());
        actionRepository.delete(action);

        if (codePlan != null) {
            planMitigationService.recalculerStatut(codePlan);
        }
    }

    // ================= MAPPER =================
/**
     * Vrai si la requête change la planification de l'action (et non
     * seulement son suivi d'exécution : statut, inscription au PTAR).
     */
    private boolean planificationModifiee(Action action, ActionRequest request,
                                          PlanMitigation plan, Agent responsable) {
        java.math.BigDecimal ancienCout = action.getCoutEstimatif();
        java.math.BigDecimal nouveauCout = request.getCoutEstimatif();
        boolean coutModifie = ancienCout == null
                ? nouveauCout != null
                : nouveauCout == null || ancienCout.compareTo(nouveauCout) != 0;

        return coutModifie
                || !java.util.Objects.equals(videVersNull(action.getSourceFinancement()), videVersNull(request.getSourceFinancement()))
                || !java.util.Objects.equals(videVersNull(action.getLigneBudgetaire()), videVersNull(request.getLigneBudgetaire()))
                || !java.util.Objects.equals(videVersNull(action.getCodeBudget()), videVersNull(request.getCodeBudget()))
                || !action.getLibelles().equals(normaliser(request.getLibelles()))
                || !java.util.Objects.equals(videVersNull(action.getCodeRisque()), videVersNull(request.getCodeRisque()))
                || !java.util.Objects.equals(videVersNull(action.getBonnePratique()), videVersNull(request.getBonnePratique()))
                || !java.util.Objects.equals(action.getDateDebut(), request.getDateDebut())
                || !java.util.Objects.equals(action.getDateFin(), request.getDateFin())
                || !java.util.Objects.equals(
                        action.getPlanMitigation() == null ? null : action.getPlanMitigation().getCode(),
                        plan == null ? null : plan.getCode())
                || action.getResponsable() == null
                || !action.getResponsable().getMatricule().equals(responsable.getMatricule())
                // Programmation PTAR (le suivi : valeur réalisée, commentaire, n'en fait pas partie)
                || !java.util.Objects.equals(action.getTauxPrevuT1(), request.getTauxPrevuT1())
                || !java.util.Objects.equals(action.getTauxPrevuT2(), request.getTauxPrevuT2())
                || !java.util.Objects.equals(action.getTauxPrevuT3(), request.getTauxPrevuT3())
                || !java.util.Objects.equals(action.getTauxPrevuT4(), request.getTauxPrevuT4())
                || action.getModeExecution() != request.getModeExecution()
                || (request.getModePoidsActions() == ModeCalculMaitrise.PONDERE
                    && !java.util.Objects.equals(action.getPoids(), request.getPoids()));
    }

    // ================= PROGRAMMATION PTAR =================

    /** Les taux prévus des quatre trimestres ne dépassent pas 100 % au total */
    private static void validerTauxPrevus(ActionRequest r) {
        int total = java.util.stream.Stream.of(r.getTauxPrevuT1(), r.getTauxPrevuT2(), r.getTauxPrevuT3(), r.getTauxPrevuT4())
                .filter(java.util.Objects::nonNull).mapToInt(Integer::intValue).sum();
        if (total > 100) {
            throw new RuntimeException("La somme des taux prévus des quatre trimestres ne peut pas dépasser 100 % (actuellement "
                    + total + " %).");
        }
    }

    private static void appliquerProgrammation(Action action, ActionRequest r) {
        action.setTauxPrevuT1(r.getTauxPrevuT1())
                .setTauxPrevuT2(r.getTauxPrevuT2())
                .setTauxPrevuT3(r.getTauxPrevuT3())
                .setTauxPrevuT4(r.getTauxPrevuT4())
                .setModeExecution(r.getModeExecution())
                .setValeurRealisee(r.getValeurRealisee())
                .setCommentaireEcart(videVersNull(r.getCommentaireEcart()));
    }

    /**
     * Pondération des actions du risque. Appliquée seulement si la requête
     * la précise (modePoidsActions) : une création par import, sans ces
     * champs, garde le mode du risque sans contrôle de la somme.
     *
     * Mode PONDERE : les poids des actions non annulées du risque (celle-ci
     * et les autres, éventuellement modifiés par poidsAutresActions) doivent
     * totaliser 100 %.
     */
    private void appliquerPonderation(Risque risque, Action action, ActionRequest r) {
        ModeCalculMaitrise mode = r.getModePoidsActions();
        if (mode == null) return;
        if (risque.getModePoidsActions() != mode) {
            risqueRepository.save(risque.setModePoidsActions(mode));
        }
        if (mode == ModeCalculMaitrise.LINEAIRE) {
            if (action.getPoids() != null) actionRepository.save(action.setPoids(null));
            return;
        }

        boolean annulee = action.getStatut() == StatutAction.ANNULEE;
        action.setPoids(annulee ? null : r.getPoids());
        java.util.Map<String, Integer> autresPoids = r.getPoidsAutresActions() != null ? r.getPoidsAutresActions() : java.util.Map.of();
        List<Action> autres = actionRepository.findByCodeRisque(risque.getCode()).stream()
                .filter(a -> !a.getCode().equals(action.getCode()) && a.getStatut() != StatutAction.ANNULEE)
                .toList();

        int total = 0;
        if (!annulee) {
            if (action.getPoids() == null) {
                throw new RuntimeException("Indiquez le poids de l'action (mode pondéré).");
            }
            total += action.getPoids();
        }
        for (Action autre : autres) {
            Integer poids = autresPoids.containsKey(autre.getCode()) ? autresPoids.get(autre.getCode()) : autre.getPoids();
            if (poids == null || poids < 0 || poids > 100) {
                throw new RuntimeException("Indiquez un poids entre 0 et 100 % pour l'action " + autre.getCode() + ".");
            }
            total += poids;
            if (!poids.equals(autre.getPoids())) {
                planMitigationService.preparerModificationPlanification(autre.getPlanMitigation());
                actionRepository.save(autre.setPoids(poids));
            }
        }
        if ((!annulee || !autres.isEmpty()) && total != 100) {
            throw new RuntimeException("La somme des poids des actions du risque doit être égale à 100 % (actuellement "
                    + total + " %).");
        }
        actionRepository.save(action);
    }

    /** Pondération actuelle des actions (non annulées) d'un risque, pour le formulaire */
    @Override
    @Transactional(readOnly = true)
    public PonderationActionsResponse ponderation(String codeRisque) {
        Risque risque = risqueRepository.findByCode(codeRisque)
                .orElseThrow(() -> new RuntimeException("Risque introuvable : " + codeRisque));
        List<PonderationActionsResponse.ActionPoids> actions = actionRepository.findByCodeRisque(codeRisque).stream()
                .filter(a -> a.getStatut() != StatutAction.ANNULEE)
                .sorted(java.util.Comparator.comparing(Action::getCode))
                .map(a -> new PonderationActionsResponse.ActionPoids(a.getCode(), String.join(" ; ", a.getLibelles()), a.getPoids()))
                .toList();
        return new PonderationActionsResponse(risque.getModePoidsActions(), actions);
    }

        private static List<String> normaliser(List<String> libelles) {
        if (libelles == null) return List.of();
        return libelles.stream()
                .filter(java.util.Objects::nonNull)
                .map(String::trim)
                .filter(l -> !l.isEmpty())
                .collect(Collectors.toList());
    }

    private static String videVersNull(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.trim();
    }

    private ActionResponse toResponse(Action action, java.util.Map<String, Risque> risques, java.util.Map<String, Long> nombres) {

        ActionResponse response = new ActionResponse(
                action.getCode(),
                action.getLibelles(),
                action.getDateDebut(),
                action.getDateFin(),
                action.getStatut(),
                action.getPlanMitigation() != null ? action.getPlanMitigation().getCode() : null,
                action.getCodeRisque(),
                action.getBonnePratique(),
                action.getResponsable().getMatricule(),
                action.getResponsable().getNom()
        );

        return response
                .setCoutEstimatif(action.getCoutEstimatif())
                .setSourceFinancement(action.getSourceFinancement())
                .setLigneBudgetaire(action.getLigneBudgetaire())
                .setInscritPta(action.getInscritPta())
                .setIncidenceFinanciere(action.isIncidenceFinanciere())
                .setCodeBudget(action.getCodeBudget())
                .setModePoidsActions(mode(action, risques))
                .setPoids(action.getPoids())
                .setPoidsEffectif(poidsEffectif(action, mode(action, risques), nombres))
                .setTauxPrevuT1(action.getTauxPrevuT1())
                .setTauxPrevuT2(action.getTauxPrevuT2())
                .setTauxPrevuT3(action.getTauxPrevuT3())
                .setTauxPrevuT4(action.getTauxPrevuT4())
                .setModeExecution(action.getModeExecution())
                .setValeurPrevue(action.getValeurPrevue())
                .setValeurRealisee(action.getValeurRealisee())
                .setPpg(action.getPpg())
                .setEtatPerformance(action.getEtatPerformance())
                .setLibelleEtatPerformance(action.getEtatPerformance() != null ? action.getEtatPerformance().getLibelle() : null)
                .setCommentaireEcart(action.getCommentaireEcart());
    }

    private static ModeCalculMaitrise mode(Action action, java.util.Map<String, Risque> risques) {
        Risque r = action.getCodeRisque() != null ? risques.get(action.getCodeRisque()) : null;
        return r != null ? r.getModePoidsActions() : ModeCalculMaitrise.LINEAIRE;
    }

    /** Poids saisi en mode pondéré ; 100 / n (n actions non annulées du risque) en mode linéaire */
    public static Double poidsEffectif(Action action, ModeCalculMaitrise mode, java.util.Map<String, Long> nombres) {
        if (action.getStatut() == StatutAction.ANNULEE) return null;
        if (mode == ModeCalculMaitrise.PONDERE) {
            return action.getPoids() != null ? action.getPoids().doubleValue() : null;
        }
        long n = action.getCodeRisque() != null ? nombres.getOrDefault(action.getCodeRisque(), 1L) : 1L;
        return Math.round(10000.0 / Math.max(n, 1)) / 100.0;
    }
}