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
import org.springframework.stereotype.Service;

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
    public ActionResponse create(ActionRequest request) {

        if (request.getDateFin().isBefore(request.getDateDebut())) {
            throw new RuntimeException("Date de fin invalide");
        }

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
                .setInscritPta(request.getInscritPta())
                .setPlanMitigation(plan)
                .setResponsable(responsable);

        Action saved = actionRepository.save(action);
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

    // ================= GET ALL =================
    @Override
    public List<ActionResponse> getAll() {

        return actionRepository.findAll()
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // ================= UPDATE BY CODE =================
    @Override
    public ActionResponse update(String code, ActionRequest request) {

        Action action = actionRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Action introuvable : " + code));

        if (request.getDateFin().isBefore(request.getDateDebut())) {
            throw new RuntimeException("Date de fin invalide");
        }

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
        // d'exécution (statut, inscription au PTA) reste toujours possible.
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
                .setInscritPta(request.getInscritPta())
                .setPlanMitigation(plan)
                .setResponsable(responsable);

        Action saved = actionRepository.save(action);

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
     * seulement son suivi d'exécution : statut, inscription au PTA).
     */
    private boolean planificationModifiee(Action action, ActionRequest request,
                                          PlanMitigation plan, Agent responsable) {
        java.math.BigDecimal ancienCout = action.getCoutEstimatif();
        java.math.BigDecimal nouveauCout = request.getCoutEstimatif();
        boolean coutModifie = ancienCout == null
                ? nouveauCout != null
                : nouveauCout == null || ancienCout.compareTo(nouveauCout) != 0;

        return coutModifie
                || !action.getLibelles().equals(normaliser(request.getLibelles()))
                || !java.util.Objects.equals(videVersNull(action.getCodeRisque()), videVersNull(request.getCodeRisque()))
                || !java.util.Objects.equals(videVersNull(action.getBonnePratique()), videVersNull(request.getBonnePratique()))
                || !java.util.Objects.equals(action.getDateDebut(), request.getDateDebut())
                || !java.util.Objects.equals(action.getDateFin(), request.getDateFin())
                || !java.util.Objects.equals(
                        action.getPlanMitigation() == null ? null : action.getPlanMitigation().getCode(),
                        plan == null ? null : plan.getCode())
                || action.getResponsable() == null
                || !action.getResponsable().getMatricule().equals(responsable.getMatricule());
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

    private ActionResponse toResponse(Action action) {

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
                .setInscritPta(action.getInscritPta())
                .setIncidenceFinanciere(action.isIncidenceFinanciere());
    }
}