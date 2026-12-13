package com.example.SIGR.services;

import com.example.SIGR.dto.request.PlanMitigationRequest;
import com.example.SIGR.dto.response.PlanMitigationResponse;

import com.example.SIGR.dto.request.AvisRisqueRequest;
import com.example.SIGR.entity.Action;
import com.example.SIGR.entity.AvisRisque;
import com.example.SIGR.entity.EtapeValidation;
import com.example.SIGR.entity.Evaluation;
import com.example.SIGR.entity.TypeElementCircuit;
import com.example.SIGR.entity.PlanMitigation;
import com.example.SIGR.entity.Processus;
import com.example.SIGR.entity.Risque;
import com.example.SIGR.entity.UniteAdministrative;
import com.example.SIGR.entity.StatutAction;
import com.example.SIGR.entity.StatutPlanMitigation;

import com.example.SIGR.repository.ActionRepository;
import com.example.SIGR.repository.EvaluationRepository;
import com.example.SIGR.repository.PlanMitigationRepository;
import com.example.SIGR.repository.RisqueRepository;
import com.example.SIGR.repository.IndicateurPerformanceRepository;
import com.example.SIGR.dto.request.GenerationPlanMitigationRequest;
import com.example.SIGR.entity.IndicateurPerformance;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class PlanMitigationServiceImpl implements PlanMitigationService {

    private final PlanMitigationRepository repository;
    private final RisqueRepository risqueRepository;
    private final ActionRepository actionRepository;
    private final EvaluationRepository evaluationRepository;
    private final CircuitValidationService circuit;
    private final IndicateurPerformanceRepository indicateurRepository;

    public PlanMitigationServiceImpl(
            PlanMitigationRepository repository,
            RisqueRepository risqueRepository,
            ActionRepository actionRepository,
            EvaluationRepository evaluationRepository,
            CircuitValidationService circuit,
            IndicateurPerformanceRepository indicateurRepository
    ) {
        this.indicateurRepository = indicateurRepository;
        this.repository = repository;
        this.risqueRepository = risqueRepository;
        this.actionRepository = actionRepository;
        this.evaluationRepository = evaluationRepository;
        this.circuit = circuit;
    }

    // ================= CREATE =================
    @Override
    public PlanMitigationResponse create(PlanMitigationRequest request) {

        // ✅ Vérification doublon libellé à la création
        if (repository.existsByLibelle(request.getLibelle())) {
            throw new RuntimeException(
                    "Un plan de mitigation avec ce libellé existe déjà : " + request.getLibelle()
            );
        }

        // ================= RISQUES =================
        List<Risque> risques = request.getCodesRisques().stream()
                .map(codeRisque -> risqueRepository.findByCode(codeRisque)
                        .orElseThrow(() ->
                                new RuntimeException("Risque introuvable : " + codeRisque)
                        ))
                .collect(Collectors.toList());

        // ================= GENERATION CODE =================
        // Format : PM_<sigleUA><séquence sur 3 chiffres>, séquence propre à l'UA
        // du PREMIER risque de la liste (représentatif, cf. comportement
        // historique lorsque le plan ne portait qu'un seul risque).
        String sigleUnite = risques.get(0).getProcessus().getUnite().getCode();
        long compteur = repository.countByRisque_Processus_Unite_Code(sigleUnite) + 1;

        String code = "PM_" + sigleUnite + String.format("%03d", compteur);
        while (repository.existsByCode(code)) {
            compteur++;
            code = "PM_" + sigleUnite + String.format("%03d", compteur);
        }

        // ================= CREATION =================
        PlanMitigation plan = new PlanMitigation();

        plan.setCode(code);
        plan.setLibelle(request.getLibelle());
        plan.setDescription(request.getDescription());
        plan.setDateCreation(request.getDateCreation());
        // Le statut est désormais entièrement piloté par le système : PLANIFIE
        // à la création (aucune action liée pour l'instant), puis EN_COURS/
        // TERMINE selon les actions (voir recalculerStatut), et CLOTURE via
        // l'action dédiée du CCI (voir cloturer()) — jamais saisi manuellement.
        plan.setStatut(StatutPlanMitigation.PLANIFIE);
        plan.setRisques(risques);

        return toResponse(repository.save(plan));
    }

    // ================= GÉNÉRATION AUTOMATIQUE =================
    @Override
    @Transactional
    public PlanMitigationResponse generer(String code, GenerationPlanMitigationRequest request) {
        PlanMitigation existant = code == null ? null : repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Plan introuvable : " + code));

        Set<String> processusChoisis = Set.copyOf(request.codesProcessus());

        // ----- Actions (lues à travers le filtre ministère) -----
        List<Action> actions = actionRepository.findByCodeIn(request.codesActions());
        if (actions.size() != Set.copyOf(request.codesActions()).size()) {
            throw new RuntimeException("Une ou plusieurs actions sont introuvables.");
        }

        // Risques couverts, déduits des actions (ordre conservé, sans doublon)
        Map<String, Risque> risques = new LinkedHashMap<>();
        for (Action a : actions) {
            if (a.getPlanMitigation() != null && (existant == null || !a.getPlanMitigation().getId().equals(existant.getId()))) {
                throw new RuntimeException("L'action " + a.getCode() + " appartient déjà au plan " + a.getPlanMitigation().getCode() + ".");
            }
            if (a.getCodeRisque() == null || a.getCodeRisque().isBlank()) {
                throw new RuntimeException("L'action " + a.getCode() + " n'est rattachée à aucun risque.");
            }
            Risque r = risques.computeIfAbsent(a.getCodeRisque(), c -> risqueRepository.findByCode(c)
                    .orElseThrow(() -> new RuntimeException("Risque introuvable : " + c)));
            verifierPerimetre(r.getProcessus(), processusChoisis, request.codeUnite(), "L'action " + a.getCode());
        }

        // ----- Indicateurs -----
        List<String> codesIndicateurs = request.codesIndicateurs() == null ? List.of() : request.codesIndicateurs();
        List<IndicateurPerformance> indicateurs = codesIndicateurs.isEmpty() ? List.of() : indicateurRepository.findByCodeIn(codesIndicateurs);
        if (indicateurs.size() != Set.copyOf(codesIndicateurs).size()) {
            throw new RuntimeException("Un ou plusieurs indicateurs sont introuvables.");
        }
        for (IndicateurPerformance i : indicateurs) {
            if (i.getPlanMitigation() != null && (existant == null || !i.getPlanMitigation().getId().equals(existant.getId()))) {
                throw new RuntimeException("L'indicateur " + i.getCode() + " appartient déjà au plan " + i.getPlanMitigation().getCode() + ".");
            }
            verifierPerimetre(i.getProcessus(), processusChoisis, request.codeUnite(), "L'indicateur " + i.getCode());
            if (i.getRisque() != null) risques.putIfAbsent(i.getRisque().getCode(), i.getRisque());
        }

        // ----- Contenu déduit -----
        List<Processus> processus = risques.values().stream().map(Risque::getProcessus)
                .collect(Collectors.toMap(Processus::getCode, p -> p, (x, y) -> x, LinkedHashMap::new))
                .values().stream().toList();
        UniteAdministrative unite = processus.get(0).getUnite();

        PlanMitigationRequest contenu = new PlanMitigationRequest();
        contenu.setLibelle(libelleUnique(libelleGenere(unite, processus), code));
        contenu.setDescription(descriptionGeneree(unite, processus, risques.values(), actions, indicateurs));
        contenu.setDateCreation(existant != null ? existant.getDateCreation() : LocalDate.now());
        contenu.setCodesRisques(List.copyOf(risques.keySet()));

        PlanMitigationResponse reponse = existant == null ? create(contenu) : updateByCode(code, contenu);
        PlanMitigation plan = repository.findByCode(reponse.getCode())
                .orElseThrow(() -> new RuntimeException("Plan introuvable : " + reponse.getCode()));

        // ----- Rattachement : les éléments retirés de la sélection sont détachés -----
        Set<String> codesA = actions.stream().map(Action::getCode).collect(Collectors.toSet());
        for (Action a : actionRepository.findByPlanMitigation(plan)) {
            if (!codesA.contains(a.getCode())) actionRepository.save(a.setPlanMitigation(null));
        }
        actions.forEach(a -> actionRepository.save(a.setPlanMitigation(plan)));

        Set<String> codesI = indicateurs.stream().map(IndicateurPerformance::getCode).collect(Collectors.toSet());
        for (IndicateurPerformance i : indicateurRepository.findByPlanMitigation(plan)) {
            if (!codesI.contains(i.getCode())) indicateurRepository.save(i.setPlanMitigation(null));
        }
        indicateurs.forEach(i -> indicateurRepository.save(i.setPlanMitigation(plan)));

        recalculerStatut(plan.getCode());
        return getByCode(plan.getCode());
    }

    private static void verifierPerimetre(Processus p, Set<String> processusChoisis, String codeUnite, String element) {
        if (p == null || !processusChoisis.contains(p.getCode())) {
            throw new RuntimeException(element + " ne relève d'aucun des processus choisis.");
        }
        if (codeUnite != null && !codeUnite.isBlank()
                && (p.getUnite() == null
                    || !(codeUnite.equals(p.getUnite().getCode()) || codeUnite.equals(p.getUnite().getId())))) {
            throw new RuntimeException(element + " ne relève pas de l'unité administrative choisie.");
        }
    }

    private static String libelleGenere(UniteAdministrative unite, List<Processus> processus) {
        String perimetre = processus.size() == 1 ? processus.get(0).getLibelle() : processus.size() + " processus";
        return tronquer("Plan de mitigation – " + unite.getLibelle() + " – " + perimetre, 190);
    }

    /** Évite la règle « libellé unique » en numérotant les homonymes */
    private String libelleUnique(String base, String codeCourant) {
        String libelle = base;
        int n = 2;
        while (codeCourant == null ? repository.existsByLibelle(libelle) : repository.existsByLibelleAndCodeNot(libelle, codeCourant)) {
            libelle = base + " (" + n++ + ")";
        }
        return libelle;
    }

    private static String descriptionGeneree(UniteAdministrative unite, List<Processus> processus,
                                             java.util.Collection<Risque> risques, List<Action> actions,
                                             List<IndicateurPerformance> indicateurs) {
        BigDecimal cout = actions.stream().map(Action::getCoutEstimatif).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String texte = "Plan généré automatiquement le " + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                + ". Unité administrative : " + unite.getLibelle()
                + ". Processus : " + processus.stream().map(Processus::getLibelle).collect(Collectors.joining(", "))
                + ". Risques couverts : " + risques.stream().map(Risque::getCode).collect(Collectors.joining(", "))
                + ". " + actions.size() + " action(s)"
                + (cout.signum() > 0 ? " pour un coût estimatif de " + String.format("%,.0f", cout).replace(',', ' ') + " FCFA" : "")
                + ", " + indicateurs.size() + " indicateur(s).";
        return tronquer(texte, 1000);
    }

    private static String tronquer(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    // ================= GET BY CODE =================
    @Override
    public PlanMitigationResponse getByCode(String code) {

        PlanMitigation plan = repository.findByCode(code)
                .orElseThrow(() ->
                        new RuntimeException("Plan introuvable : " + code)
                );

        return toResponse(plan);
    }

    // ================= GET ALL =================
    @Override
    public List<PlanMitigationResponse> getAll() {
        return repository.findAll()
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // ================= UPDATE =================
    @Override
    public PlanMitigationResponse updateByCode(String code, PlanMitigationRequest request) {

        PlanMitigation plan = repository.findByCode(code)
                .orElseThrow(() ->
                        new RuntimeException("Plan introuvable : " + code)
                );

        circuit.verifierModifiable(TypeElementCircuit.PLAN_MITIGATION, plan.getValidation());

        // ✅ Vérification doublon libellé à la mise à jour (exclut le plan courant)
        if (repository.existsByLibelleAndCodeNot(request.getLibelle(), code)) {
            throw new RuntimeException(
                    "Un plan de mitigation avec ce libellé existe déjà : " + request.getLibelle()
            );
        }

        List<Risque> risques = request.getCodesRisques().stream()
                .map(codeRisque -> risqueRepository.findByCode(codeRisque)
                        .orElseThrow(() ->
                                new RuntimeException("Risque introuvable : " + codeRisque)
                        ))
                .collect(Collectors.toList());

        plan.setLibelle(request.getLibelle());
        plan.setDescription(request.getDescription());
        plan.setDateCreation(request.getDateCreation());
        // Le statut n'est pas repris ici : il est piloté par le système
        // (voir create() et recalculerStatut()).
        plan.setRisques(risques);

        // Un plan validé qui est modifié doit être revalidé
        circuit.apresModification(plan.getValidation());

        return toResponse(repository.save(plan));
    }

    // ================= CLÔTURE (CCI) =================
    @Override
    public PlanMitigationResponse cloturer(String code) {

        PlanMitigation plan = repository.findByCode(code)
                .orElseThrow(() ->
                        new RuntimeException("Plan introuvable : " + code)
                );

        if (plan.getStatut() == StatutPlanMitigation.CLOTURE) {
            throw new RuntimeException("Ce plan est déjà clôturé.");
        }

        plan.setStatut(StatutPlanMitigation.CLOTURE);

        return toResponse(repository.save(plan));
    }

    // ================= RECALCUL AUTOMATIQUE =================
    @Override
    public void recalculerStatut(String codePlanMitigation) {

        PlanMitigation plan = repository.findByCode(codePlanMitigation)
                .orElseThrow(() ->
                        new RuntimeException("Plan introuvable : " + codePlanMitigation)
                );

        // Une fois clôturé par le CCI, plus aucun recalcul automatique.
        if (plan.getStatut() == StatutPlanMitigation.CLOTURE) {
            return;
        }

        List<Action> actions = actionRepository.findByPlanMitigation(plan);

        if (actions.isEmpty()) {
            plan.setStatut(StatutPlanMitigation.PLANIFIE);
        } else if (actions.stream().allMatch(a -> a.getStatut() == StatutAction.TERMINEE)) {
            plan.setStatut(StatutPlanMitigation.TERMINE);
        } else {
            plan.setStatut(StatutPlanMitigation.EN_COURS);
        }

        repository.save(plan);
    }

    // ================= DELETE =================
    @Override
    public void deleteByCode(String code) {

        PlanMitigation plan = repository.findByCode(code)
                .orElseThrow(() ->
                        new RuntimeException("Plan introuvable : " + code)
                );

        circuit.verifierModifiable(TypeElementCircuit.PLAN_MITIGATION, plan.getValidation());
        repository.delete(plan);
    }

    // ================= CIRCUIT DE VALIDATION (IGF 2.3) =================

    /**
     * Le Manager Risque transmet au CCI le plan (actions, coûts,
     * responsables, délais, indicateurs). Validations successives : chaque
     * risque traité doit être validé, ainsi que sa dernière évaluation.
     */
    @Override
    public PlanMitigationResponse transmettre(String code) {
        PlanMitigation plan = repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Plan introuvable : " + code));

        if (actionRepository.findByPlanMitigation(plan).isEmpty()) {
            throw new RuntimeException(
                    "Ce plan ne contient aucune action : planifiez au moins une action avant de le transmettre."
            );
        }

        for (Risque risque : plan.getRisques()) {
            if (risque.getEtapeValidation() != EtapeValidation.VALIDEE) {
                throw new RuntimeException(
                        "Le risque " + risque.getCode() + " doit d'abord être validé (CCI puis DG) avant de transmettre ce plan."
                );
            }
            Evaluation derniere = evaluationRepository.findFirstByRisqueOrderByCreatedAtDesc(risque).orElse(null);
            if (derniere == null || !derniere.getValidation().estValide()) {
                throw new RuntimeException(
                        "L'évaluation du risque " + risque.getCode() + " doit d'abord être validée (CCI puis DG) avant de transmettre ce plan."
                );
            }
        }

        circuit.transmettre(TypeElementCircuit.PLAN_MITIGATION, plan.getValidation());
        PlanMitigation saved = repository.save(plan);
        notifier(saved, EtapeValidation.FORMALISATION, null);
        return toResponse(saved);
    }

    /** Avis du CCI (pré-validation) ou du DG (validation) */
    @Override
    public PlanMitigationResponse validerAvis(String code, AvisRisqueRequest request) {
        PlanMitigation plan = repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Plan introuvable : " + code));

        EtapeValidation depart = circuit.rendreAvis(TypeElementCircuit.PLAN_MITIGATION, plan.getValidation(), request);
        PlanMitigation saved = repository.save(plan);
        notifier(saved, depart, request.getAvis());
        return toResponse(saved);
    }

    /**
     * Appelé avant toute modification de la planification d'un plan
     * (ajout, suppression ou modification d'une action ou d'un indicateur,
     * hors suivi d'exécution) : refusée pendant la validation, et un plan
     * déjà validé revient en formulation pour être revalidé.
     */
    @Override
    public void preparerModificationPlanification(PlanMitigation plan) {
        if (plan == null) return;
        circuit.verifierModifiable(TypeElementCircuit.PLAN_MITIGATION, plan.getValidation());
        if (plan.getValidation().estValide()) {
            circuit.apresModification(plan.getValidation());
            repository.save(plan);
        }
    }

    private void notifier(PlanMitigation plan, EtapeValidation depart, AvisRisque avis) {
        List<Risque> risques = plan.getRisques();
        circuit.notifier(TypeElementCircuit.PLAN_MITIGATION, plan.getCode(), plan.getLibelle(),
                risques != null && !risques.isEmpty() ? risques.get(0).getProcessus() : null,
                depart, avis, plan.getValidation().getMotif());
    }

    // ================= RESPONSE =================
    private PlanMitigationResponse toResponse(PlanMitigation plan) {

        List<Risque> risques = plan.getRisques();

        // Processus et UA déduits des risques couverts (sans doublon, ordre conservé)
        List<Processus> processus = risques == null ? List.of() : risques.stream()
                .map(Risque::getProcessus).filter(java.util.Objects::nonNull)
                .collect(Collectors.toMap(Processus::getCode, p -> p, (a, b) -> a, java.util.LinkedHashMap::new))
                .values().stream().toList();
        List<UniteAdministrative> unites = processus.stream()
                .map(Processus::getUnite).filter(java.util.Objects::nonNull)
                .collect(Collectors.toMap(UniteAdministrative::getCode, u -> u, (a, b) -> a, java.util.LinkedHashMap::new))
                .values().stream().toList();

        return new PlanMitigationResponse(
                plan.getId(),
                plan.getCode(),
                plan.getLibelle(),
                plan.getDescription(),
                plan.getDateCreation(),
                plan.getStatut(),
                risques != null ? risques.stream().map(Risque::getCode).collect(Collectors.toList()) : null,
                risques != null ? risques.stream().map(Risque::getLibelle).collect(Collectors.toList()) : null
        ).withValidation(plan.getValidation()).withPerimetre(
                processus.stream().map(Processus::getCode).collect(Collectors.toList()),
                processus.stream().map(Processus::getLibelle).collect(Collectors.toList()),
                unites.stream().map(UniteAdministrative::getCode).collect(Collectors.toList()),
                unites.stream().map(UniteAdministrative::getLibelle).collect(Collectors.toList()))
                .withCout(lignesCout(plan));
    }

    /** Rubrique « Coût » consolidée : actions à incidence financière du plan */
    private static List<PlanMitigationResponse.LigneCout> lignesCout(PlanMitigation plan) {
        if (plan.getActions() == null) return List.of();
        return plan.getActions().stream()
                .filter(Action::isIncidenceFinanciere)
                .map(a -> new PlanMitigationResponse.LigneCout(
                        a.getCode(),
                        String.join(" ; ", a.getLibelles()),
                        a.getCoutEstimatif(),
                        a.getSourceFinancement(),
                        a.getLigneBudgetaire(),
                        a.getResponsable() != null
                                ? (a.getResponsable().getNom() + " " + a.getResponsable().getPrenoms()).trim()
                                : null,
                        a.getDateFin(),
                        a.getInscritPta()))
                .collect(Collectors.toList());
    }
}