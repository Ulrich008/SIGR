package com.example.SIGR.services;

import com.example.SIGR.dto.request.AvisRisqueRequest;
import com.example.SIGR.dto.request.ValidationGlobaleRequest;
import com.example.SIGR.dto.response.ValidationGlobaleResponse;
import com.example.SIGR.dto.response.ValidationGlobaleResponse.CompteurElement;
import com.example.SIGR.dto.response.ValidationGlobaleResponse.ElementBloquant;
import com.example.SIGR.dto.response.ValidationGlobaleResponse.EtatConsolidationResponse;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.*;
import com.example.SIGR.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Validation globale (IGF 2.3) : une fois chaque processus, risque,
 * évaluation et plan de mitigation validé (circuit Manager -> CCI -> DG),
 *
 * 1. le CCI consolide tous les processus / risques de tous les
 *    départements opérationnels du ministère ;
 * 2. il transmet le bloc au DG (Responsable Risque) pour validation globale ;
 * 3. le DG, en validant, envoie tout le bloc au SGM qui préside le CMMR ;
 * 4. le CMMR (SGM) rend la validation finale.
 *
 * Différer ou Rejeter (DG ou CMMR, motif obligatoire) ramène le bloc en
 * consolidation chez le CCI. Le plan d'audit (point « e ») n'en fait pas
 * partie : la consigne de l'IGF est d'attendre.
 */
@Service
public class ValidationGlobaleService {

    private static final Logger log = LoggerFactory.getLogger(ValidationGlobaleService.class);

    private final ValidationGlobaleRepository repository;
    private final MinistereRepository ministereRepository;
    private final MinistereService ministereService;
    private final ProcessusRepository processusRepository;
    private final RisqueRepository risqueRepository;
    private final EvaluationRepository evaluationRepository;
    private final PlanMitigationRepository planMitigationRepository;
    private final NotificationService notificationService;

    public ValidationGlobaleService(
            ValidationGlobaleRepository repository,
            MinistereRepository ministereRepository,
            MinistereService ministereService,
            ProcessusRepository processusRepository,
            RisqueRepository risqueRepository,
            EvaluationRepository evaluationRepository,
            PlanMitigationRepository planMitigationRepository,
            NotificationService notificationService
    ) {
        this.repository = repository;
        this.ministereRepository = ministereRepository;
        this.ministereService = ministereService;
        this.processusRepository = processusRepository;
        this.risqueRepository = risqueRepository;
        this.evaluationRepository = evaluationRepository;
        this.planMitigationRepository = planMitigationRepository;
        this.notificationService = notificationService;
    }

    // ================= LECTURE =================

    public List<ValidationGlobaleResponse> lister() {
        return repository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public ValidationGlobaleResponse obtenir(String code) {
        return toResponse(trouver(code));
    }

    /** Avancement de la consolidation du ministère courant (avant d'ouvrir un bloc) */
    public EtatConsolidationResponse etatConsolidation(String codeMinistere) {
        return calculerConsolidation(resoudreMinistere(codeMinistere).getCode());
    }

    // ================= CONSOLIDATION (CCI) =================

    public ValidationGlobaleResponse creer(ValidationGlobaleRequest request) {
        exigerProfil("CCI", "Seul le CCI peut ouvrir la consolidation");

        Ministere ministere = resoudreMinistere(request.getCodeMinistere());

        if (repository.existsByMinistere_CodeAndEtapeNot(ministere.getCode(), EtapeBloc.VALIDEE)) {
            throw new RuntimeException(
                    "Une consolidation est déjà en cours pour ce ministère : terminez-la avant d'en ouvrir une autre."
            );
        }

        int annee = request.getAnnee() != null ? request.getAnnee() : LocalDate.now().getYear();
        long rang = repository.countByMinistere_Code(ministere.getCode()) + 1;
        String code = "VG_" + ministere.getCode() + "_" + annee + "_" + rang;
        while (repository.existsByCode(code)) {
            rang++;
            code = "VG_" + ministere.getCode() + "_" + annee + "_" + rang;
        }

        String libelle = request.getLibelle() != null && !request.getLibelle().isBlank()
                ? request.getLibelle()
                : "Cartographie des risques " + annee;

        ValidationGlobale bloc = new ValidationGlobale()
                .setCode(code)
                .setLibelle(libelle)
                .setAnnee(annee)
                .setMinistere(ministere)
                .setEtape(EtapeBloc.CONSOLIDATION);

        return toResponse(repository.save(bloc));
    }

    /** Le CCI transmet le bloc consolidé au DG pour validation globale */
    public ValidationGlobaleResponse transmettreAuDg(String code) {
        exigerProfil("CCI", "Seul le CCI peut transmettre le bloc consolidé au DG");

        ValidationGlobale bloc = trouver(code);
        if (bloc.getEtape() != EtapeBloc.CONSOLIDATION) {
            throw new RuntimeException("Ce bloc n'est pas en consolidation chez le CCI.");
        }

        EtatConsolidationResponse etat = exigerConsolidationComplete(bloc);

        bloc.setContenu(compte(etat, "PROCESSUS"), compte(etat, "RISQUE"),
                        compte(etat, "EVALUATION"), compte(etat, "PLAN_MITIGATION"))
                .setEtape(EtapeBloc.DG)
                .setAvis(AvisRisque.EN_ATTENTE);

        ValidationGlobale saved = repository.save(bloc);
        notifier(saved, EtapeBloc.CONSOLIDATION, null);
        return toResponse(saved);
    }

    // ================= AVIS DU DG PUIS DU CMMR (SGM) =================

    public ValidationGlobaleResponse rendreAvis(String code, AvisRisqueRequest request) {
        ValidationGlobale bloc = trouver(code);
        EtapeBloc etapeActuelle = bloc.getEtape();

        if (etapeActuelle != EtapeBloc.DG && etapeActuelle != EtapeBloc.CMMR) {
            throw new RuntimeException("Ce bloc n'attend aucun avis (en consolidation ou déjà validé).");
        }

        if (etapeActuelle == EtapeBloc.DG) {
            exigerProfil("RESPONSABLE_RISQUES", "Ce bloc attend la validation globale du DG (Responsable Risque)");
        } else {
            exigerProfil("CMMR", "Ce bloc attend la validation finale du SGM (CMMR)");
        }

        if (request.getAvis() == null || request.getAvis() == AvisRisque.EN_ATTENTE) {
            throw new RuntimeException("Avis invalide : choisissez Valider, Différer ou Rejeter");
        }
        boolean motifRequis = request.getAvis() != AvisRisque.VALIDE;
        if (motifRequis && (request.getMotif() == null || request.getMotif().isBlank())) {
            throw new RuntimeException("Le motif est obligatoire en cas de différé ou de rejet");
        }

        if (request.getAvis() == AvisRisque.VALIDE) {
            // Un élément a pu être modifié (et donc repasser en formulation)
            // depuis la consolidation : on ne valide qu'un bloc intact.
            exigerConsolidationComplete(bloc);
            bloc.setEtape(etapeActuelle == EtapeBloc.DG ? EtapeBloc.CMMR : EtapeBloc.VALIDEE);

            // Validation finale du SGM (CMMR) : les risques du bloc entrent
            // dans la cartographie définitive (consolidation complète, donc
            // tous validés avec une dernière évaluation validée).
            if (etapeActuelle == EtapeBloc.CMMR) {
                List<Risque> risques = risqueRepository
                        .findByProcessus_Unite_Ministere_Code(bloc.getMinistere().getCode());
                risques.forEach(r -> r.marquerDefinitif(bloc.getCode()));
                risqueRepository.saveAll(risques);
            }
        } else {
            bloc.setEtape(EtapeBloc.CONSOLIDATION);
        }

        bloc.setAvis(request.getAvis())
                .setMotif(request.getMotif())
                .setMatriculeEmetteurAvis(SecurityUtils.getCurrentUser());

        ValidationGlobale saved = repository.save(bloc);
        notifier(saved, etapeActuelle, request.getAvis());
        return toResponse(saved);
    }

    public void supprimer(String code) {
        exigerProfil("CCI", "Seul le CCI peut supprimer un bloc en consolidation");
        ValidationGlobale bloc = trouver(code);
        if (bloc.getEtape() != EtapeBloc.CONSOLIDATION) {
            throw new RuntimeException("Seul un bloc en consolidation peut être supprimé.");
        }
        repository.delete(bloc);
    }

    // ================= CONSOLIDATION : CALCUL =================

    private EtatConsolidationResponse exigerConsolidationComplete(ValidationGlobale bloc) {
        EtatConsolidationResponse etat = calculerConsolidation(bloc.getMinistere().getCode());
        if (!etat.complet) {
            int n = etat.elementsBloquants.size();
            throw new RuntimeException(
                    "Consolidation incomplète : " + (n == 0
                            ? "aucun processus ni risque à valider."
                            : n + " élément(s) ne sont pas encore validés (voir la liste des éléments bloquants).")
            );
        }
        return etat;
    }

    /**
     * Tous les processus, risques, dernières évaluations et plans du
     * ministère doivent être validés ; chaque risque doit être évalué.
     */
    private EtatConsolidationResponse calculerConsolidation(String codeMinistere) {
        List<ElementBloquant> bloquants = new ArrayList<>();
        List<CompteurElement> compteurs = new ArrayList<>();

        List<Processus> processus = processusRepository.findByUnite_Ministere_Code(codeMinistere);
        int pValides = 0;
        for (Processus p : processus) {
            if (p.getValidation().estValide()) pValides++;
            else bloquants.add(new ElementBloquant("PROCESSUS", p.getCode(), p.getLibelle(), p.getValidation().getEtape().name()));
        }
        compteurs.add(new CompteurElement("PROCESSUS", "Processus", processus.size(), pValides));

        List<Risque> risques = risqueRepository.findByProcessus_Unite_Ministere_Code(codeMinistere);
        int rValides = 0, eTotal = 0, eValides = 0;
        for (Risque r : risques) {
            EtapeValidation etape = r.getEtapeValidation() != null ? r.getEtapeValidation() : EtapeValidation.FORMALISATION;
            if (etape == EtapeValidation.VALIDEE) rValides++;
            else bloquants.add(new ElementBloquant("RISQUE", r.getCode(), r.getLibelle(), etape.name()));

            Evaluation derniere = evaluationRepository.findFirstByRisqueOrderByCreatedAtDesc(r).orElse(null);
            if (derniere == null) {
                bloquants.add(new ElementBloquant("EVALUATION", r.getCode(), r.getLibelle(), "NON_EVALUE"));
            } else {
                eTotal++;
                if (derniere.getValidation().estValide()) eValides++;
                else bloquants.add(new ElementBloquant("EVALUATION", derniere.getCode(), r.getLibelle(),
                        derniere.getValidation().getEtape().name()));
            }
        }
        compteurs.add(new CompteurElement("RISQUE", "Risques", risques.size(), rValides));
        compteurs.add(new CompteurElement("EVALUATION", "Évaluations", eTotal, eValides));

        List<PlanMitigation> plans = planMitigationRepository.findByMinistere(codeMinistere);
        int plValides = 0;
        for (PlanMitigation pl : plans) {
            if (pl.getValidation().estValide()) plValides++;
            else bloquants.add(new ElementBloquant("PLAN_MITIGATION", pl.getCode(), pl.getLibelle(), pl.getValidation().getEtape().name()));
        }
        compteurs.add(new CompteurElement("PLAN_MITIGATION", "Plans de mitigation", plans.size(), plValides));

        EtatConsolidationResponse etat = new EtatConsolidationResponse();
        etat.compteurs = compteurs;
        etat.elementsBloquants = bloquants;
        etat.complet = !processus.isEmpty() && !risques.isEmpty() && bloquants.isEmpty();
        return etat;
    }

    private static int compte(EtatConsolidationResponse etat, String type) {
        return etat.compteurs.stream().filter(c -> c.type.equals(type)).mapToInt(c -> c.total).findFirst().orElse(0);
    }

    // ================= OUTILS =================

    private ValidationGlobale trouver(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Bloc de validation introuvable : " + code));
    }

    private Ministere resoudreMinistere(String codeDemande) {
        String code = SecurityUtils.hasAuthority("SUPER_ADMIN") && codeDemande != null && !codeDemande.isBlank()
                ? codeDemande
                : ministereService.getCodeMinistereOfCurrentUser();
        if (code == null) {
            throw new RuntimeException("Aucun ministère : votre compte n'est rattaché à aucun ministère.");
        }
        return ministereRepository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Ministère introuvable : " + code));
    }

    private void exigerProfil(String profil, String message) {
        if (!SecurityUtils.hasAuthority("SUPER_ADMIN") && !SecurityUtils.hasAuthority(profil)) {
            throw new AccessDeniedException(message);
        }
    }

    private void notifier(ValidationGlobale bloc, EtapeBloc depart, AvisRisque avis) {
        try {
            notificationService.notifierCircuitBloc(bloc, depart, avis);
        } catch (Exception e) {
            log.warn("Notification de la validation globale impossible pour {}", bloc.getCode(), e);
        }
    }

    private ValidationGlobaleResponse toResponse(ValidationGlobale b) {
        ValidationGlobaleResponse r = new ValidationGlobaleResponse();
        r.id = b.getId();
        r.code = b.getCode();
        r.libelle = b.getLibelle();
        r.annee = b.getAnnee();
        r.codeMinistere = b.getMinistere() != null ? b.getMinistere().getCode() : null;
        r.nomMinistere = b.getMinistere() != null ? b.getMinistere().getNom() : null;
        r.etape = b.getEtape();
        r.avis = b.getAvis();
        r.motif = b.getMotif();
        r.emetteurAvis = b.getMatriculeEmetteurAvis();
        r.dateDerniereEtape = b.getDateDerniereEtape();
        r.dateCreation = b.getCreatedAt();
        r.nbProcessus = b.getNbProcessus();
        r.nbRisques = b.getNbRisques();
        r.nbEvaluations = b.getNbEvaluations();
        r.nbPlans = b.getNbPlans();
        if (b.getEtape() == EtapeBloc.CONSOLIDATION && b.getMinistere() != null) {
            r.consolidation = calculerConsolidation(b.getMinistere().getCode());
        }
        return r;
    }
}
