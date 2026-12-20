package com.example.SIGR.services;

import com.example.SIGR.entity.Action;

import com.example.SIGR.dto.response.NotificationResponse;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Détection des situations à notifier + persistance d'une notification
 * par destinataire concerné (ciblage par rôle métier/étape du circuit de
 * validation). Reprend les règles de l'ancien AlerteServiceImpl (calcul
 * à la volée, sans destinataire ni état lu/non-lu) en y ajoutant :
 *  - un destinataire précis par notification (au lieu d'une liste plate
 *    visible de tous),
 *  - une déduplication (pas de nouvelle ligne tant que la précédente
 *    identique n'est pas lue),
 *  - une nouvelle règle "risque en attente de validation" ciblant le
 *    profil (PILOTE/CCI/CMMR) correspondant à l'étape courante.
 */
@Service
public class NotificationServiceImpl implements NotificationService {

    private final RisqueRepository risqueRepository;
    private final PlanMitigationRepository planMitigationRepository;
    private final ActionRepository actionRepository;
    private final IndicateurPerformanceRepository indicateurPerformanceRepository;
    private final AgentRepository agentRepository;
    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    private final ParametreSystemeService parametres;
    private final RapportControleInterneRepository rapportCIRepository;
    private final ProcessusRepository processusRepository;
    private final EvaluationRepository evaluationRepository;
    private final ValidationGlobaleRepository validationGlobaleRepository;

    public NotificationServiceImpl(
            RisqueRepository risqueRepository,
            PlanMitigationRepository planMitigationRepository,
            ActionRepository actionRepository,
            IndicateurPerformanceRepository indicateurPerformanceRepository,
            AgentRepository agentRepository,
            NotificationRepository notificationRepository,
            EmailService emailService,
            ParametreSystemeService parametres,
            RapportControleInterneRepository rapportCIRepository,
            ProcessusRepository processusRepository,
            EvaluationRepository evaluationRepository,
            ValidationGlobaleRepository validationGlobaleRepository
    ) {
        this.processusRepository = processusRepository;
        this.evaluationRepository = evaluationRepository;
        this.validationGlobaleRepository = validationGlobaleRepository;
        this.parametres = parametres;
        this.rapportCIRepository = rapportCIRepository;
        this.risqueRepository = risqueRepository;
        this.planMitigationRepository = planMitigationRepository;
        this.actionRepository = actionRepository;
        this.indicateurPerformanceRepository = indicateurPerformanceRepository;
        this.agentRepository = agentRepository;
        this.notificationRepository = notificationRepository;
        this.emailService = emailService;
    }

    @Override
    // Transaction : les relations paresseuses (plan → risques, action → plan)
    // doivent pouvoir être chargées pendant tout le balayage.
    @Transactional
    public List<NotificationResponse> genererNotifications() {
        List<Notification> creees = new ArrayList<>();

        for (Risque risque : risqueRepository.findAll()) {
            if (risque.getStatut() != StatutRisque.ACTIF && risque.getStatut() != StatutRisque.EN_COURS) {
                continue;
            }
            detecterMitigationManquante(risque, creees);
        }

        // Circuit de validation : élément transmis non traité, ou renvoyé
        // en formulation et non corrigé, au-delà du délai d'alerte
        for (Risque risque : risqueRepository.findAll()) {
            detecterCircuitEnRetard(TypeElementCircuit.RISQUE, risque.getCode(), risque.getLibelle(),
                    risque.getProcessus(), risque.getEtapeValidation(), risque.getAvis(),
                    risque.getDateDerniereEtape() != null ? risque.getDateDerniereEtape() : risque.getUpdatedAt(), creees);
        }
        for (Processus p : processusRepository.findAll()) {
            EtatValidation v = p.getValidation();
            detecterCircuitEnRetard(TypeElementCircuit.PROCESSUS, p.getCode(), p.getLibelle(), p,
                    v.getEtape(), v.getAvis(), dateEtape(v, p.getUpdatedAt()), creees);
        }
        for (Evaluation e : evaluationRepository.findAll()) {
            EtatValidation v = e.getValidation();
            Risque r = e.getRisque();
            detecterCircuitEnRetard(TypeElementCircuit.EVALUATION, e.getCode(),
                    r != null ? "Évaluation du risque " + r.getCode() : e.getCode(),
                    r != null ? r.getProcessus() : null,
                    v.getEtape(), v.getAvis(), dateEtape(v, e.getUpdatedAt()), creees);
        }
        for (PlanMitigation plan : planMitigationRepository.findAll()) {
            EtatValidation v = plan.getValidation();
            Processus p = plan.getRisques() == null ? null : plan.getRisques().stream()
                    .map(Risque::getProcessus).filter(java.util.Objects::nonNull).findFirst().orElse(null);
            detecterCircuitEnRetard(TypeElementCircuit.PLAN_MITIGATION, plan.getCode(), plan.getLibelle(), p,
                    v.getEtape(), v.getAvis(), dateEtape(v, plan.getUpdatedAt()), creees);
        }
        for (ValidationGlobale bloc : validationGlobaleRepository.findAll()) {
            detecterBlocEnRetard(bloc, creees);
        }

        for (Action action : actionRepository.findAll()) {
            detecterEcheanceAction(action, creees);
            detecterActionFinanciereHorsPta(action, creees);
        }

        for (IndicateurPerformance indicateur : indicateurPerformanceRepository.findAll()) {
            if (indicateur.getSeuilAlerte() != null) {
                detecterEcheanceIndicateur(indicateur, creees);
            }
        }

        for (RapportControleInterne rapport : rapportCIRepository.findAll()) {
            detecterRecommandationCIEchue(rapport, creees);
        }

        // Notification immédiate par email des seules nouveautés
        // CRITIQUE/HAUTE — les MOYENNE/FAIBLE restent in-app uniquement
        // pour éviter de noyer les destinataires sous les emails.
        envoyerEmails(creees);

        return creees.stream().map(this::toResponse).collect(Collectors.toList());
    }

    // ================= RÈGLES DE DÉTECTION =================

    private void detecterMitigationManquante(Risque risque, List<Notification> creees) {
        List<PlanMitigation> plans = planMitigationRepository.findByRisquesContaining(risque);

        if (plans.isEmpty()) {
            // Laisse le délai d'alerte pour définir un plan après l'identification du risque
            if (!delaiDepasse(risque.getCreatedAt())) return;
            creerPourProfils(
                    TypeNotification.RISQUE_SANS_MITIGATION,
                    "Risque sans plan de mitigation",
                    "Le risque '" + risque.getLibelle() + "' n'a aucun plan de mitigation défini.",
                    risque.getCode(),
                    risque.getLibelle(),
                    SeveriteAlerte.CRITIQUE,
                    risque,
                    List.of("MANAGER_RISQUE", "RESPONSABLE_ACTION"),
                    creees
            );
            return;
        }

        boolean hasActionEnCours = plans.stream()
                .flatMap(plan -> actionRepository.findByPlanMitigation(plan).stream())
                .anyMatch(action -> action.getStatut() == StatutAction.EN_COURS);

        LocalDateTime dernierPlan = plans.stream().map(PlanMitigation::getCreatedAt)
                .filter(java.util.Objects::nonNull).max(LocalDateTime::compareTo).orElse(null);
        if (!hasActionEnCours && delaiDepasse(dernierPlan)) {
            creerPourProfils(
                    TypeNotification.RISQUE_SANS_ACTIONS_EN_COURS,
                    "Risque sans actions en cours",
                    "Le risque '" + risque.getLibelle() + "' a des plans de mitigation mais aucune action en cours.",
                    risque.getCode(),
                    risque.getLibelle(),
                    SeveriteAlerte.HAUTE,
                    risque,
                    List.of("RESPONSABLE_ACTION"),
                    creees
            );
        }
    }

    // ================= DÉLAI D'ALERTE =================

    /** Délai au-delà duquel une action attendue non faite devient une alerte (72 h par défaut) */
    private Duration delaiAlerte() {
        return Duration.ofHours(parametres.getInt(ParametreSystemeService.ALERTE_DELAI_HEURES));
    }

    /** Vrai si la situation dure depuis plus que le délai d'alerte */
    private boolean delaiDepasse(LocalDateTime depuis) {
        return depuis != null && depuis.plus(delaiAlerte()).isBefore(LocalDateTime.now());
    }

    /** Délai exprimé en jours (arrondi supérieur), rythme des rappels d'une alerte persistante */
    private int joursDelai() {
        return (int) Math.max(1, Math.ceil(delaiAlerte().toHours() / 24.0));
    }

    private String libelleDelai() {
        long h = delaiAlerte().toHours();
        return h + " h";
    }

    private static final java.time.format.DateTimeFormatter FR =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm");

    private static LocalDateTime dateEtape(EtatValidation v, LocalDateTime repli) {
        return v.getDateDerniereEtape() != null ? v.getDateDerniereEtape() : repli;
    }

    /**
     * Alerte du circuit de validation (processus, risque, évaluation, plan) :
     * - transmis au CCI ou au DG et toujours sans avis au-delà du délai :
     *   alerte au profil qui doit rendre son avis ;
     * - différé ou rejeté, revenu en formulation et non retransmis au-delà
     *   du délai : alerte au Manager Risque qui doit le corriger.
     * Rappel au même rythme tant que la situation dure ; l'alerte est close
     * (marquée lue) dès que l'élément avance dans le circuit.
     */
    private void detecterCircuitEnRetard(TypeElementCircuit type, String code, String libelle, Processus processus,
                                         EtapeValidation etape, AvisRisque avis, LocalDateTime depuis,
                                         List<Notification> creees) {
        if (code == null || etape == null || !delaiDepasse(depuis)) return;
        String codeMinistere = resoudreCodeMinistere(processus);
        if (codeMinistere == null) return;
        String elt = type.getArticle() + " '" + libelle + "' (" + code + ")";

        String profil = profilDecideur(etape);
        if (profil != null) {
            String quoi = etape == EtapeValidation.CCI ? "pré-validation" : "validation";
            alerterProfils(TypeNotification.VALIDATION_EN_RETARD,
                    type.getNom() + " en attente de votre " + quoi + " depuis plus de " + libelleDelai(),
                    capitaliser(elt) + " vous a été " + type.accorder("transmis") + " le " + FR.format(depuis)
                            + " et attend toujours votre " + quoi + ". Merci de rendre votre avis (Valider / Différer / Rejeter).",
                    code, libelle, SeveriteAlerte.HAUTE, processus, codeMinistere, List.of(profil), creees);
            return;
        }
        if (etape == EtapeValidation.FORMALISATION && (avis == AvisRisque.DIFFERE || avis == AvisRisque.REJETE)) {
            alerterProfils(type == TypeElementCircuit.RISQUE ? TypeNotification.RISQUE_EN_ATTENTE_TRANSMISSION : TypeNotification.CORRECTION_EN_RETARD,
                    type.getNom() + " à corriger depuis plus de " + libelleDelai(),
                    capitaliser(elt) + " a été " + type.accorder(avis == AvisRisque.DIFFERE ? "différé" : "rejeté")
                            + " le " + FR.format(depuis) + " et n'a pas encore été " + type.accorder("corrigé")
                            + " ni " + type.accorder("retransmis") + ". Merci de le corriger puis de le retransmettre.",
                    code, libelle, SeveriteAlerte.HAUTE, processus, codeMinistere, List.of("MANAGER_RISQUE"), creees);
        }
    }

    /** Bloc consolidé en attente du DG ou du CMMR, ou renvoyé au CCI, au-delà du délai */
    private void detecterBlocEnRetard(ValidationGlobale bloc, List<Notification> creees) {
        if (bloc.getMinistere() == null || !delaiDepasse(
                bloc.getDateDerniereEtape() != null ? bloc.getDateDerniereEtape() : bloc.getUpdatedAt())) return;
        LocalDateTime depuis = bloc.getDateDerniereEtape() != null ? bloc.getDateDerniereEtape() : bloc.getUpdatedAt();
        String elt = "La cartographie consolidée '" + bloc.getLibelle() + "' (" + bloc.getCode() + ")";
        String m = bloc.getMinistere().getCode();

        if (bloc.getEtape() == EtapeBloc.DG || bloc.getEtape() == EtapeBloc.CMMR) {
            String profil = bloc.getEtape() == EtapeBloc.DG ? "RESPONSABLE_RISQUES" : "CMMR";
            alerterProfils(TypeNotification.VALIDATION_EN_RETARD,
                    "Cartographie consolidée en attente de votre validation depuis plus de " + libelleDelai(),
                    elt + " vous a été transmise le " + FR.format(depuis) + " et attend toujours votre validation.",
                    bloc.getCode(), bloc.getLibelle(), SeveriteAlerte.HAUTE, null, m, List.of(profil), creees);
        } else if (bloc.getEtape() == EtapeBloc.CONSOLIDATION
                && (bloc.getAvis() == AvisRisque.DIFFERE || bloc.getAvis() == AvisRisque.REJETE)) {
            alerterProfils(TypeNotification.CORRECTION_EN_RETARD,
                    "Cartographie consolidée à reprendre depuis plus de " + libelleDelai(),
                    elt + " a été renvoyée en consolidation le " + FR.format(depuis) + " et n'a pas encore été retransmise.",
                    bloc.getCode(), bloc.getLibelle(), SeveriteAlerte.HAUTE, null, m, List.of("CCI"), creees);
        }
    }

    /** Alerte aux profils d'un ministère, rappelée au rythme du délai tant qu'elle dure */
    private void alerterProfils(TypeNotification type, String titre, String description, String code, String libelle,
                                SeveriteAlerte severite, Processus processus, String codeMinistere,
                                List<String> profils, List<Notification> creees) {
        Set<Agent> destinataires = new LinkedHashSet<>();
        for (String profil : profils) {
            destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, profil));
        }
        persisterRelance(type, titre, description, code, libelle, severite, processus, destinataires, joursDelai(), creees);
    }

    private void detecterEcheanceIndicateur(IndicateurPerformance indicateur, List<Notification> creees) {
        LocalDate aujourdHui = LocalDate.now();
        // Même source que IndicateurPerformance.getStatut() (affiché et
        // compté côté liste des indicateurs) : la date de fin propre à
        // l'indicateur, indépendamment d'une action ou d'un plan de
        // mitigation lié. Utiliser la date de fin d'une action liée ici
        // désynchronisait la notification du statut réellement affiché,
        // et privait d'alerte tout indicateur sans action rattachée.
        LocalDate dateFin = indicateur.getDateFin();
        if (dateFin == null) return;

        long joursRestants = ChronoUnit.DAYS.between(aujourdHui, dateFin);
        Processus processus = indicateur.getProcessus();

        if (aujourdHui.isAfter(indicateur.getSeuilAlerte())) {
            if (!delaiDepasse(indicateur.getSeuilAlerte().plusDays(1).atStartOfDay())) return;
            creerPourProfils(
                    TypeNotification.INDICATEUR_SEUIL_DEPASSE,
                    "Seuil d'alerte dépassé",
                    "L'indicateur '" + indicateur.getLibelle() + "' a dépassé son seuil d'alerte. " +
                            "Date de fin : " + dateFin + " (" + joursRestants + " jours).",
                    indicateur.getCode(),
                    indicateur.getLibelle(),
                    SeveriteAlerte.HAUTE,
                    processus,
                    List.of("RESPONSABLE_ACTION"),
                    creees
            );
        } else if (joursRestants <= 7) {
            creerPourProfils(
                    TypeNotification.INDICATEUR_ECHEANCE_PROCHE,
                    "Échéance proche",
                    "L'indicateur '" + indicateur.getLibelle() + "' approche de sa date de fin. " +
                            "Date de fin : " + dateFin + " (" + joursRestants + " jours restants).",
                    indicateur.getCode(),
                    indicateur.getLibelle(),
                    SeveriteAlerte.MOYENNE,
                    processus,
                    List.of("RESPONSABLE_ACTION"),
                    creees
            );
        }
    }

    /**
     * IGF 1.5 + DGI (alertes et relances automatiques) — pour chaque action
     * de mitigation non terminée ni annulée :
     * - avant l'échéance (délai paramétrable, 7 jours par défaut) :
     *   ACTION_ECHEANCE_PROCHE, une seule fois ;
     * - après l'échéance : ACTION_EN_RETARD, relancée à intervalle
     *   paramétrable (7 jours par défaut) tant que l'action n'est pas
     *   terminée, qu'elle ait été lue ou non ;
     * - retard persistant (15 jours par défaut) : ACTION_ESCALADE vers le
     *   supérieur dans l'organisation des risques (pilote propriétaire du
     *   processus et Responsable des risques / DG du ministère).
     * Destinataires des deux premières : le responsable de l'action et les
     * Managers Risque du ministère. Toutes partent aussi par courriel.
     */
    private void detecterEcheanceAction(Action action, List<Notification> creees) {
        if (action.getDateFin() == null) return;
        if (action.getStatut() == StatutAction.TERMINEE || action.getStatut() == StatutAction.ANNULEE) return;

        LocalDate aujourdHui = LocalDate.now();
        long joursRestants = ChronoUnit.DAYS.between(aujourdHui, action.getDateFin());
        String libelle = libelleAction(action);
        int joursAvant = parametres.getInt(ParametreSystemeService.ALERTE_JOURS_AVANT_ECHEANCE);
        int intervalle = parametres.getInt(ParametreSystemeService.RELANCE_INTERVALLE_JOURS);
        int seuilEscalade = parametres.getInt(ParametreSystemeService.ESCALADE_JOURS_RETARD);

        if (joursRestants < 0) {
            long retard = -joursRestants;
            // Alerte une fois le délai écoulé après l'échéance (fin de journée)
            if (!delaiDepasse(action.getDateFin().plusDays(1).atStartOfDay())) return;
            creerRelancePourAction(
                    action,
                    TypeNotification.ACTION_EN_RETARD,
                    "Relance : action de mitigation en retard",
                    "L'action '" + libelle + "' (" + action.getCode() + ") devait être achevée le "
                            + action.getDateFin() + " (" + retard + " jour(s) de retard). "
                            + "Merci de la réaliser ou de mettre à jour son statut.",
                    SeveriteAlerte.HAUTE,
                    intervalle,
                    creees
            );
            if (retard >= seuilEscalade) {
                escaladerAction(action, libelle, retard, intervalle, creees);
            }
        } else if (joursRestants <= joursAvant) {
            creerRelancePourAction(
                    action,
                    TypeNotification.ACTION_ECHEANCE_PROCHE,
                    "Échéance d'action proche",
                    "L'action '" + libelle + "' (" + action.getCode() + ") arrive à échéance le "
                            + action.getDateFin() + " (" + joursRestants + " jour(s) restant(s)).",
                    SeveriteAlerte.MOYENNE,
                    // une seule alerte par période d'avant-échéance
                    joursAvant + 1,
                    creees
            );
        }
    }

    /** Destinataires habituels d'une action, avec relance espacée */
    private void creerRelancePourAction(Action action, TypeNotification type, String titre, String description,
                                        SeveriteAlerte severite, int intervalleJours, List<Notification> creees) {
        Processus processus = processusDe(action);
        String codeMinistere = resoudreCodeMinistere(processus);
        if (codeMinistere == null) return;

        Set<Agent> destinataires = new LinkedHashSet<>();
        if (action.getResponsable() != null && Boolean.TRUE.equals(action.getResponsable().getEnabled())) {
            destinataires.add(action.getResponsable());
        }
        destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, "MANAGER_RISQUE"));

        persisterRelance(type, titre, description, action.getCode(), libelleAction(action), severite,
                processus, destinataires, intervalleJours, creees);
    }

    private void escaladerAction(Action action, String libelle, long retard, int intervalle, List<Notification> creees) {
        Processus processus = processusDe(action);
        String codeMinistere = resoudreCodeMinistere(processus);
        if (codeMinistere == null) return;

        Set<Agent> destinataires = new LinkedHashSet<>();
        if (processus.getProprietaire() != null && Boolean.TRUE.equals(processus.getProprietaire().getEnabled())) {
            destinataires.add(processus.getProprietaire());
        }
        destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, "RESPONSABLE_RISQUES"));
        if (action.getResponsable() != null) destinataires.remove(action.getResponsable());

        String responsable = action.getResponsable() != null
                ? action.getResponsable().getNom() + " " + action.getResponsable().getPrenoms()
                : "non désigné";
        persisterRelance(
                TypeNotification.ACTION_ESCALADE,
                "Escalade : retard persistant d'une action de mitigation",
                "L'action '" + libelle + "' (" + action.getCode() + ") du processus « " + processus.getLibelle()
                        + " » accuse " + retard + " jour(s) de retard (échéance du " + action.getDateFin()
                        + ", responsable : " + responsable + ") malgré les relances. Votre intervention est requise.",
                action.getCode(), libelle, SeveriteAlerte.CRITIQUE, processus, destinataires, intervalle, creees);
    }

    private Processus processusDe(Action action) {
        return action.getPlanMitigation() == null ? null
                : action.getPlanMitigation().getRisques().stream()
                        .map(Risque::getProcessus)
                        .filter(java.util.Objects::nonNull)
                        .findFirst()
                        .orElse(null);
    }

    /**
     * DGI — recommandations de contrôle interne : tant que le suivi d'un
     * rapport n'est pas « réalisé », chaque action corrective dont la date
     * de fin est dépassée déclenche une relance périodique au Contrôleur
     * interne et au CCI du ministère.
     */
    private void detecterRecommandationCIEchue(RapportControleInterne rapport, List<Notification> creees) {
        if (rapport.getStatutSuivi() == StatutSuiviRecommandation.REALISEE) return;
        List<ActionCorrective> echues;
        try {
            echues = rapport.getActionsCorrectivesList().stream()
                    .filter(a -> a.getDateFin() != null && delaiDepasse(a.getDateFin().plusDays(1).atStartOfDay()))
                    .toList();
        } catch (RuntimeException e) {
            return;
        }
        if (echues.isEmpty()) return;

        Processus processus = rapport.getProcessus();
        String codeMinistere = resoudreCodeMinistere(processus);
        if (codeMinistere == null && rapport.getUniteAdministrative() != null
                && rapport.getUniteAdministrative().getMinistere() != null) {
            codeMinistere = rapport.getUniteAdministrative().getMinistere().getCode();
        }
        if (codeMinistere == null) return;

        Set<Agent> destinataires = new LinkedHashSet<>();
        destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, "CONTROLEUR_INTERNE"));
        destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, "CCI"));

        String liste = echues.stream()
                .map(a -> "« " + a.getLibelle() + " » (échéance " + a.getDateFin() + ")")
                .collect(Collectors.joining(", "));
        persisterRelance(
                TypeNotification.RECOMMANDATION_CI_ECHUE,
                "Relance : recommandations de contrôle interne échues",
                "Le rapport " + rapport.getCode() + " comporte " + echues.size()
                        + " action(s) corrective(s) dont l'échéance est dépassée : " + liste
                        + ". Statut du suivi : " + (rapport.getStatutSuivi() != null ? rapport.getStatutSuivi() : "non renseigné") + ".",
                rapport.getCode(), rapport.getCode(), SeveriteAlerte.HAUTE, processus, destinataires,
                parametres.getInt(ParametreSystemeService.RELANCE_INTERVALLE_JOURS), creees);
    }

    /**
     * Relance : nouvelle notification seulement si aucune du même type n'a
     * été émise pour cet élément et ce destinataire depuis intervalleJours,
     * qu'elle ait été lue ou non (évite à la fois le silence après lecture
     * et la répétition à chaque passage horaire).
     */
    private void persisterRelance(TypeNotification type, String titre, String description, String codeElement,
                                  String libelleElement, SeveriteAlerte severite, Processus processus,
                                  Set<Agent> destinataires, int intervalleJours, List<Notification> creees) {
        LocalDateTime depuis = LocalDateTime.now().minusDays(intervalleJours);
        Set<Agent> aRelancer = new LinkedHashSet<>();
        for (Agent a : destinataires) {
            if (!notificationRepository.existsByDestinataire_MatriculeAndTypeAndCodeElementAndDateAlerteAfter(
                    a.getMatricule(), type, codeElement, depuis)) {
                aRelancer.add(a);
            }
        }
        persister(type, titre, description, codeElement, libelleElement, severite, processus, aRelancer, creees, false);
    }

    /**
     * IGF 1.5 — une action à incidence financière (coût estimatif > 0) dont
     * le budget n'est pas encore inscrit au PTAR déclenche une alerte, tant
     * que l'action n'est ni terminée ni annulée.
     */
    private void detecterActionFinanciereHorsPta(Action action, List<Notification> creees) {
        if (!action.isIncidenceFinanciere() || Boolean.TRUE.equals(action.getInscritPta())) return;
        if (action.getStatut() == StatutAction.TERMINEE || action.getStatut() == StatutAction.ANNULEE) return;
        if (!delaiDepasse(action.getCreatedAt())) return;

        creerPourActionEtProfils(
                action,
                TypeNotification.ACTION_FINANCIERE_HORS_PTA,
                "Action à incidence financière non inscrite au PTAR",
                "L'action '" + libelleAction(action) + "' (" + action.getCode() + ") a un coût estimatif de "
                        + action.getCoutEstimatif().toPlainString() + " FCFA qui n'est pas encore inscrit au PTAR.",
                SeveriteAlerte.HAUTE,
                creees
        );
    }

    private String libelleAction(Action action) {
        List<String> libelles = action.getLibelles();
        return libelles != null && !libelles.isEmpty() ? libelles.get(0) : action.getCode();
    }

    private void creerPourActionEtProfils(
            Action action,
            TypeNotification type,
            String titre,
            String description,
            SeveriteAlerte severite,
            List<Notification> creees
    ) {
        Processus processus = action.getPlanMitigation() == null ? null
                : action.getPlanMitigation().getRisques().stream()
                        .map(Risque::getProcessus)
                        .filter(java.util.Objects::nonNull)
                        .findFirst()
                        .orElse(null);
        String codeMinistere = resoudreCodeMinistere(processus);
        if (codeMinistere == null) return;

        Set<Agent> destinataires = new LinkedHashSet<>();
        if (action.getResponsable() != null && Boolean.TRUE.equals(action.getResponsable().getEnabled())) {
            destinataires.add(action.getResponsable());
        }
        destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, "MANAGER_RISQUE"));

        persister(type, titre, description, action.getCode(), libelleAction(action), severite, processus, destinataires, creees);
    }

    // ================= CIRCUIT DE VALIDATION (IGF 2.3) =================

    @Override
    public void notifierCircuitRisque(Risque risque, EtapeValidation etapeDeDepart, AvisRisque avis) {
        notifierCircuit(TypeElementCircuit.RISQUE, risque.getCode(), risque.getLibelle(),
                risque.getProcessus(), etapeDeDepart, avis, risque.getMotif());
    }

    /**
     * Notifications du circuit (IGF 2.3), communes à tous les éléments :
     * - transmission du Manager            -> CCI (à pré-valider)
     * - CCI valide                         -> DG (à valider) + Manager (info)
     * - CCI diffère / rejette              -> Manager (retour en formulation)
     * - DG valide / diffère / rejette      -> CCI + Manager
     */
    @Override
    public void notifierCircuit(
            TypeElementCircuit type,
            String code,
            String libelleElement,
            Processus processus,
            EtapeValidation etapeDeDepart,
            AvisRisque avis,
            String motifAvis
    ) {
        List<Notification> creees = new ArrayList<>();
        String nom = type.getNom();
        String elt = type.getArticle() + " '" + libelleElement + "' (" + code + ")";
        String motif = motifAvis != null && !motifAvis.isBlank() ? " Motif : " + motifAvis : "";
        String pre = type.accorder("pré-validé");
        String val = type.accorder("validé");

        // L'étape qui vient d'être traitée ne demande plus d'action
        List<TypeNotification> enAttente = type == TypeElementCircuit.RISQUE
                ? List.of(TypeNotification.RISQUE_EN_ATTENTE_VALIDATION, TypeNotification.RISQUE_EN_ATTENTE_TRANSMISSION,
                        TypeNotification.VALIDATION_EN_RETARD)
                : List.of(type.getTypeEnAttente(), TypeNotification.VALIDATION_EN_RETARD, TypeNotification.CORRECTION_EN_RETARD);
        notificationRepository.marquerLuesParElementEtTypes(code, enAttente, LocalDateTime.now());

        if (avis == null) {
            evenement(type.getTypeEnAttente(), code, libelleElement, processus,
                    nom + " à pré-valider",
                    "Le Manager Risque vous a transmis " + elt
                            + " pour pré-validation (Valider / Différer / Rejeter).",
                    SeveriteAlerte.MOYENNE, List.of("CCI"), creees);

        } else if (etapeDeDepart == EtapeValidation.CCI) {

            if (avis == AvisRisque.VALIDE) {
                evenement(type.getTypeEnAttente(), code, libelleElement, processus,
                        nom + " à valider",
                        capitaliser(elt) + " a été " + pre + " par le CCI et attend votre validation.",
                        SeveriteAlerte.MOYENNE, List.of("RESPONSABLE_RISQUES"), creees);
                evenement(type.getTypeDecision(), code, libelleElement, processus,
                        nom + " " + pre + " par le CCI",
                        capitaliser(elt) + " a été " + pre + " par le CCI et " + type.accorder("transmis") + " au Responsable Risque (DG).",
                        SeveriteAlerte.FAIBLE, List.of("MANAGER_RISQUE"), creees);
            } else {
                evenement(type.getTypeDecision(), code, libelleElement, processus,
                        nom + " " + type.accorder(libelleAvis(avis)) + " par le CCI",
                        capitaliser(elt) + " a été " + type.accorder(libelleAvis(avis))
                                + " par le CCI et revient en formulation." + motif,
                        SeveriteAlerte.HAUTE, List.of("MANAGER_RISQUE"), creees);
            }

        } else if (etapeDeDepart == EtapeValidation.RESPONSABLE) {

            if (avis == AvisRisque.VALIDE) {
                evenement(type.getTypeDecision(), code, libelleElement, processus,
                        nom + " " + val + " par le DG",
                        capitaliser(elt) + " a été " + val + " par le Responsable Risque (DG).",
                        SeveriteAlerte.FAIBLE, List.of("CCI", "MANAGER_RISQUE"), creees);
            } else {
                evenement(type.getTypeDecision(), code, libelleElement, processus,
                        nom + " " + type.accorder(libelleAvis(avis)) + " par le DG",
                        capitaliser(elt) + " a été " + type.accorder(libelleAvis(avis))
                                + " par le Responsable Risque (DG) et revient en formulation chez le Manager Risque." + motif,
                        SeveriteAlerte.HAUTE, List.of("CCI", "MANAGER_RISQUE"), creees);
            }
        }

        envoyerEmails(creees);
    }

    /**
     * Validation globale du bloc (IGF 2.3) :
     * - CCI transmet           -> DG (à valider) + Manager (info)
     * - DG valide              -> SGM / CMMR (validation finale) + CCI, Manager (info)
     * - DG diffère / rejette   -> CCI + Manager (retour en consolidation)
     * - CMMR valide / diffère / rejette -> CCI + DG + Manager
     */
    @Override
    public void notifierCircuitBloc(ValidationGlobale bloc, EtapeBloc etapeDeDepart, AvisRisque avis) {
        if (bloc.getMinistere() == null) return;
        String m = bloc.getMinistere().getCode();
        String code = bloc.getCode();
        String lib = bloc.getLibelle();
        String elt = "le bloc consolidé '" + lib + "' (" + code + ")";
        String motif = bloc.getMotif() != null && !bloc.getMotif().isBlank() ? " Motif : " + bloc.getMotif() : "";
        TypeNotification attente = TypeNotification.BLOC_EN_ATTENTE_VALIDATION;
        TypeNotification decision = TypeNotification.BLOC_DECISION_VALIDATION;
        List<Notification> creees = new ArrayList<>();

        notificationRepository.marquerLuesParElementEtTypes(code,
                List.of(attente, TypeNotification.VALIDATION_EN_RETARD, TypeNotification.CORRECTION_EN_RETARD), LocalDateTime.now());

        if (avis == null) {
            evenementMinistere(attente, code, lib, null, m, "Cartographie consolidée à valider",
                    "Le CCI vous a transmis " + elt + " (processus, risques, évaluations et plans de mitigation de tous les départements) pour validation globale.",
                    SeveriteAlerte.MOYENNE, List.of("RESPONSABLE_RISQUES"), creees);
            evenementMinistere(decision, code, lib, null, m, "Cartographie transmise au DG",
                    "Le CCI a transmis " + elt + " au Responsable Risque (DG) pour validation globale.",
                    SeveriteAlerte.FAIBLE, List.of("MANAGER_RISQUE"), creees);

        } else if (etapeDeDepart == EtapeBloc.DG) {
            if (avis == AvisRisque.VALIDE) {
                evenementMinistere(attente, code, lib, null, m, "Cartographie à valider (validation finale)",
                        "Le DG a validé " + elt + " et vous l'envoie pour validation finale.",
                        SeveriteAlerte.MOYENNE, List.of("CMMR"), creees);
                evenementMinistere(decision, code, lib, null, m, "Cartographie validée par le DG",
                        "Le DG a validé " + elt + " et l'a envoyé au SGM (CMMR) pour validation finale.",
                        SeveriteAlerte.FAIBLE, List.of("CCI", "MANAGER_RISQUE"), creees);
            } else {
                evenementMinistere(decision, code, lib, null, m, "Cartographie " + libelleAvis(avis) + "e par le DG",
                        "Le DG a " + libelleAvis(avis) + " " + elt + " : il revient en consolidation chez le CCI." + motif,
                        SeveriteAlerte.HAUTE, List.of("CCI", "MANAGER_RISQUE"), creees);
            }

        } else if (etapeDeDepart == EtapeBloc.CMMR) {
            if (avis == AvisRisque.VALIDE) {
                evenementMinistere(decision, code, lib, null, m, "Cartographie validée par le SGM (CMMR)",
                        capitaliser(elt) + " a reçu la validation finale du SGM (CMMR).",
                        SeveriteAlerte.FAIBLE, List.of("CCI", "RESPONSABLE_RISQUES", "MANAGER_RISQUE"), creees);
            } else {
                evenementMinistere(decision, code, lib, null, m, "Cartographie " + libelleAvis(avis) + "e par le SGM (CMMR)",
                        "Le SGM (CMMR) a " + libelleAvis(avis) + " " + elt + " : il revient en consolidation chez le CCI." + motif,
                        SeveriteAlerte.HAUTE, List.of("CCI", "RESPONSABLE_RISQUES", "MANAGER_RISQUE"), creees);
            }
        }

        envoyerEmails(creees);
    }

    private static String capitaliser(String texte) {
        return texte.isEmpty() ? texte : Character.toUpperCase(texte.charAt(0)) + texte.substring(1);
    }

    private void evenement(
            TypeNotification type,
            String code,
            String libelleElement,
            Processus processus,
            String titre,
            String description,
            SeveriteAlerte severite,
            List<String> codesProfils,
            List<Notification> creees
    ) {
        String codeMinistere = resoudreCodeMinistere(processus);
        if (codeMinistere == null) return;
        evenementMinistere(type, code, libelleElement, processus, codeMinistere,
                titre, description, severite, codesProfils, creees);
    }

    private void evenementMinistere(
            TypeNotification type,
            String code,
            String libelleElement,
            Processus processus,
            String codeMinistere,
            String titre,
            String description,
            SeveriteAlerte severite,
            List<String> codesProfils,
            List<Notification> creees
    ) {
        Set<Agent> destinataires = new LinkedHashSet<>();
        for (String codeProfil : codesProfils) {
            destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, codeProfil));
        }

        // Pas de déduplication : chaque transmission / avis est un événement
        persister(type, titre, description, code, libelleElement, severite,
                processus, destinataires, creees, false);
    }

    /** Profil qui doit rendre un avis à une étape donnée, ou null */
    private String profilDecideur(EtapeValidation etape) {
        if (etape == EtapeValidation.CCI) return "CCI";
        if (etape == EtapeValidation.RESPONSABLE) return "RESPONSABLE_RISQUES";
        return null;
    }

    private String libelleAvis(AvisRisque avis) {
        return switch (avis) {
            case VALIDE -> "validé";
            case DIFFERE -> "différé";
            case REJETE -> "rejeté";
            default -> "traité";
        };
    }

    /**
     * Email immédiat pour les seules notifications CRITIQUE/HAUTE — les
     * MOYENNE/FAIBLE restent in-app pour ne pas noyer les destinataires.
     */
    private void envoyerEmails(List<Notification> creees) {
        for (Notification n : creees) {
            // DGI : les alertes d'échéance et les relances partent aussi par
            // courriel, quelle que soit leur sévérité
            if (n.getSeverite() == SeveriteAlerte.CRITIQUE || n.getSeverite() == SeveriteAlerte.HAUTE
                    || n.getType() == TypeNotification.ACTION_ECHEANCE_PROCHE) {
                emailService.envoyer(
                        n.getDestinataire().getEmail(),
                        "[SIGR] " + n.getTitre(),
                        n.getDescription()
                );
            }
        }
    }

    // ================= CIBLAGE / PERSISTANCE =================

    private void creerPourProfils(
            TypeNotification type,
            String titre,
            String description,
            String codeElement,
            String libelleElement,
            SeveriteAlerte severite,
            Risque risque,
            List<String> codesProfils,
            List<Notification> creees
    ) {
        creerPourProfils(type, titre, description, codeElement, libelleElement, severite,
                risque.getProcessus(), codesProfils, creees);
    }

    private void creerPourProfils(
            TypeNotification type,
            String titre,
            String description,
            String codeElement,
            String libelleElement,
            SeveriteAlerte severite,
            Processus processus,
            List<String> codesProfils,
            List<Notification> creees
    ) {
        String codeMinistere = resoudreCodeMinistere(processus);
        if (codeMinistere == null) return;

        Set<Agent> destinataires = new LinkedHashSet<>();
        for (String codeProfil : codesProfils) {
            destinataires.addAll(agentRepository.findByMinistere_CodeAndProfil_CodeAndEnabledTrue(codeMinistere, codeProfil));
        }

        persister(type, titre, description, codeElement, libelleElement, severite, processus, destinataires, creees);
    }

    private void persister(
            TypeNotification type,
            String titre,
            String description,
            String codeElement,
            String libelleElement,
            SeveriteAlerte severite,
            Processus processus,
            Set<Agent> destinataires,
            List<Notification> creees
    ) {
        persister(type, titre, description, codeElement, libelleElement, severite,
                processus, destinataires, creees, true);
    }

    /**
     * @param dedupliquer true pour les alertes d'état (sweep horaire) : pas
     *                    de nouvelle notification tant que la précédente
     *                    identique n'est pas lue. false pour les événements
     *                    (chaque avis du circuit est une information distincte).
     */
    private void persister(
            TypeNotification type,
            String titre,
            String description,
            String codeElement,
            String libelleElement,
            SeveriteAlerte severite,
            Processus processus,
            Set<Agent> destinataires,
            List<Notification> creees,
            boolean dedupliquer
    ) {
        for (Agent destinataire : destinataires) {
            boolean dejaEnAttente = dedupliquer && notificationRepository
                    .existsByDestinataire_MatriculeAndTypeAndCodeElementAndLuFalse(
                            destinataire.getMatricule(), type, codeElement
                    );
            if (dejaEnAttente) continue;

            Notification notification = new Notification()
                    .setType(type)
                    .setTitre(titre)
                    .setDescription(description)
                    .setCodeElement(codeElement)
                    .setLibelleElement(libelleElement)
                    .setCodeProcessus(processus != null ? processus.getCode() : null)
                    .setLibelleProcessus(processus != null ? processus.getLibelle() : null)
                    .setSeverite(severite)
                    .setDateAlerte(LocalDateTime.now())
                    .setDestinataire(destinataire)
                    .setLu(false);

            creees.add(notificationRepository.save(notification));
        }
    }

    @Override
    public int notifierAgents(TypeNotification type, String titre, String description, String codeElement,
                              String libelleElement, SeveriteAlerte severite,
                              java.util.Collection<Agent> destinataires, boolean dedupliquer) {
        List<Notification> creees = new ArrayList<>();
        persister(type, titre, description, codeElement, libelleElement, severite,
                null, new LinkedHashSet<>(destinataires), creees, dedupliquer);
        envoyerEmails(creees);
        return creees.size();
    }

    private String resoudreCodeMinistere(Processus processus) {
        if (processus == null || processus.getUnite() == null || processus.getUnite().getMinistere() == null) {
            return null;
        }
        return processus.getUnite().getMinistere().getCode();
    }

    // ================= LECTURE =================

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> listerPourMinistere(String codeMinistere, CategorieNotification categorie) {
        List<Notification> liste = categorie == null
                ? notificationRepository.findByDestinataire_Ministere_CodeOrderByDateAlerteDesc(codeMinistere)
                : notificationRepository.findByDestinataire_Ministere_CodeAndCategorieOrderByDateAlerteDesc(codeMinistere, categorie);
        return liste.stream().map(n -> {
            Agent a = n.getDestinataire();
            String nom = ((a.getPrenoms() != null ? a.getPrenoms() + " " : "") + (a.getNom() != null ? a.getNom() : "")).trim();
            String profil = a.getProfil() != null ? a.getProfil().getLibelle() : null;
            return toResponse(n).avecDestinataire(a.getMatricule(), nom.isEmpty() ? a.getMatricule() : nom, profil);
        }).collect(Collectors.toList());
    }

    @Override
    public List<NotificationResponse> listerPourAgent(String matricule, CategorieNotification categorie) {
        List<Notification> liste = categorie == null
                ? notificationRepository.findByDestinataire_MatriculeOrderByDateAlerteDesc(matricule)
                : notificationRepository.findByDestinataire_MatriculeAndCategorieOrderByDateAlerteDesc(matricule, categorie);
        return liste.stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public long compterNonLuesPourAgent(String matricule, CategorieNotification categorie) {
        return categorie == null
                ? notificationRepository.countByDestinataire_MatriculeAndLuFalse(matricule)
                : notificationRepository.countByDestinataire_MatriculeAndLuFalseAndCategorie(matricule, categorie);
    }

    @Override
    public NotificationResponse obtenirParId(String id, String matricule) {
        Notification notification = notificationRepository.findByIdAndDestinataire_Matricule(id, matricule)
                .orElseThrow(() -> new RuntimeException("Notification introuvable : " + id));
        return toResponse(notification);
    }

    @Override
    public NotificationResponse marquerCommeLue(String id, String matricule) {
        Notification notification = notificationRepository.findByIdAndDestinataire_Matricule(id, matricule)
                .orElseThrow(() -> new RuntimeException("Notification introuvable : " + id));

        if (!Boolean.TRUE.equals(notification.getLu())) {
            notification.setLu(true);
            notification.setDateLecture(LocalDateTime.now());
            notification = notificationRepository.save(notification);
        }
        return toResponse(notification);
    }

    @Override
    public void marquerToutesCommeLues(String matricule, CategorieNotification categorie) {
        List<Notification> nonLues = categorie == null
                ? notificationRepository.findByDestinataire_MatriculeAndLuFalse(matricule)
                : notificationRepository.findByDestinataire_MatriculeAndLuFalseAndCategorie(matricule, categorie);
        LocalDateTime maintenant = LocalDateTime.now();
        for (Notification n : nonLues) {
            n.setLu(true);
            n.setDateLecture(maintenant);
        }
        notificationRepository.saveAll(nonLues);
    }

    // ================= RESPONSE =================

    private NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getType(),
                n.getTitre(),
                n.getDescription(),
                n.getCodeElement(),
                n.getLibelleElement(),
                n.getCodeProcessus(),
                n.getLibelleProcessus(),
                n.getSeverite(),
                n.getDateAlerte(),
                n.getLu(),
                n.getDateLecture()
        );
    }
}
