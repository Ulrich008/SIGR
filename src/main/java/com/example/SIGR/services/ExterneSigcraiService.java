package com.example.SIGR.services;

import com.example.SIGR.dto.response.externe.PlanAuditExterne;
import com.example.SIGR.dto.response.externe.PlanMitigationExterne;
import com.example.SIGR.dto.response.externe.RisqueRegistreExterne;
import com.example.SIGR.entity.*;
import com.example.SIGR.repository.EvaluationRepository;
import com.example.SIGR.repository.PlanAuditRepository;
import com.example.SIGR.repository.PlanMitigationRepository;
import com.example.SIGR.repository.RisqueRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * Données en lecture seule pour le logiciel d'audit SIGCRAI (IGF 2.4) :
 * registre des risques, plans de mitigation et plan d'audit, tous
 * ministères confondus (filtrables par codeMinistere).
 *
 * Aucun filtre Hibernate ministère/UA n'est actif sur ces routes
 * (/api/externe/** est exclu de MinistereInterceptor) : le filtrage par
 * ministère est fait ici, explicitement, sur demande de l'appelant.
 */
@Service
@Transactional(readOnly = true)
public class ExterneSigcraiService {

    private final RisqueRepository risqueRepository;
    private final EvaluationRepository evaluationRepository;
    private final PlanMitigationRepository planMitigationRepository;
    private final PlanAuditRepository planAuditRepository;

    public ExterneSigcraiService(
            RisqueRepository risqueRepository,
            EvaluationRepository evaluationRepository,
            PlanMitigationRepository planMitigationRepository,
            PlanAuditRepository planAuditRepository
    ) {
        this.risqueRepository = risqueRepository;
        this.evaluationRepository = evaluationRepository;
        this.planMitigationRepository = planMitigationRepository;
        this.planAuditRepository = planAuditRepository;
    }

    public List<RisqueRegistreExterne> registreRisques(String codeMinistere) {
        return risqueRepository.findAll().stream()
                .filter(r -> r.getStatut() != StatutRisque.SUPPRIME)
                .filter(r -> correspond(codeMinistere, ministere(r.getProcessus())))
                .map(this::versRegistre)
                .toList();
    }

    public List<PlanMitigationExterne> plansMitigation(String codeMinistere) {
        return planMitigationRepository.findAll().stream()
                .filter(p -> correspond(codeMinistere, ministere(p)))
                .map(this::versPlanMitigation)
                .toList();
    }

    public List<PlanAuditExterne> planAudit(String codeMinistere) {
        return planAuditRepository.findAll().stream()
                .filter(p -> correspond(codeMinistere, ministere(p)))
                .map(this::versPlanAudit)
                .toList();
    }

    // ================= MAPPERS =================

    private RisqueRegistreExterne versRegistre(Risque r) {
        Processus processus = r.getProcessus();
        UniteAdministrative unite = processus != null ? processus.getUnite() : null;
        Ministere ministere = unite != null ? unite.getMinistere() : null;

        RisqueRegistreExterne.DerniereEvaluation derniere = evaluationRepository
                .findFirstByRisqueOrderByCreatedAtDesc(r)
                .map(e -> new RisqueRegistreExterne.DerniereEvaluation(
                        e.getCode(),
                        e.getImpactInherent(),
                        e.getProbabiliteInherente(),
                        e.getScoreInherent(),
                        e.getPrevention(),
                        e.getProtection(),
                        e.getScoreResiduel(),
                        e.getRangPriorite(),
                        e.getCreatedAt()
                ))
                .orElse(null);

        return new RisqueRegistreExterne(
                r.getCode(),
                r.getLibelle(),
                r.getCategorie() != null ? r.getCategorie().getLibelle() : nom(r.getTypeRisque()),
                r.getFinalite(),
                r.getCauseProbableList(),
                r.getConsequenceProbableList(),
                r.getBonnesPratiquesList(),
                nom(r.getStatut()),
                nom(r.getStrategieRisque()),
                nom(r.getEtapeValidation()),
                r.getDateIdentification(),
                processus != null ? processus.getCode() : null,
                processus != null ? processus.getLibelle() : null,
                unite != null ? unite.getCode() : null,
                unite != null ? unite.getLibelle() : null,
                ministere != null ? ministere.getCode() : null,
                ministere != null ? ministere.getSigle() : null,
                derniere
        );
    }

    private PlanMitigationExterne versPlanMitigation(PlanMitigation p) {
        List<PlanMitigationExterne.ActionExterne> actions = p.getActions() == null ? List.of()
                : p.getActions().stream()
                .map(a -> new PlanMitigationExterne.ActionExterne(
                        a.getCode(),
                        a.getLibelles(),
                        a.getCodeRisque(),
                        a.getBonnePratique(),
                        a.getDateDebut(),
                        a.getDateFin(),
                        nom(a.getStatut()),
                        a.getCoutEstimatif(),
                        a.getInscritPta(),
                        a.getResponsable() != null ? a.getResponsable().getMatricule() : null,
                        a.getResponsable() != null
                                ? (a.getResponsable().getNom() + " " + a.getResponsable().getPrenoms()).trim()
                                : null
                ))
                .toList();

        Ministere ministere = ministere(p);

        return new PlanMitigationExterne(
                p.getCode(),
                p.getLibelle(),
                p.getDescription(),
                p.getDateCreation(),
                nom(p.getStatut()),
                p.getRisques().stream().map(Risque::getCode).toList(),
                ministere != null ? ministere.getCode() : null,
                actions
        );
    }

    private PlanAuditExterne versPlanAudit(PlanAudit p) {
        UniteAdministrative unite = p.getUniteAdministrative();
        Ministere ministere = ministere(p);
        return new PlanAuditExterne(
                p.getCode(),
                p.getLibelle(),
                p.getDateCreation(),
                unite != null ? unite.getCode() : null,
                unite != null ? unite.getLibelle() : null,
                ministere != null ? ministere.getCode() : null,
                p.getProcessus() != null ? p.getProcessus().getCode() : null,
                p.getRisque() != null ? p.getRisque().getCode() : null,
                nom(p.getAuditPropose()),
                nom(p.getTypeRevue()),
                p.getObjectifAudit(),
                p.getEffetAuditIndicatif(),
                p.getRecommandation(),
                nom(p.getStatutSuivi())
        );
    }

    // ================= OUTILS =================

    private Ministere ministere(Processus processus) {
        if (processus == null || processus.getUnite() == null) return null;
        return processus.getUnite().getMinistere();
    }

    private Ministere ministere(PlanMitigation plan) {
        return plan.getRisques().stream()
                .map(r -> ministere(r.getProcessus()))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private Ministere ministere(PlanAudit plan) {
        if (plan.getUniteAdministrative() != null && plan.getUniteAdministrative().getMinistere() != null) {
            return plan.getUniteAdministrative().getMinistere();
        }
        return ministere(plan.getProcessus());
    }

    private boolean correspond(String codeMinistereDemande, Ministere ministere) {
        if (codeMinistereDemande == null || codeMinistereDemande.isBlank()) return true;
        return ministere != null && codeMinistereDemande.equalsIgnoreCase(ministere.getCode());
    }

    private String nom(Enum<?> valeur) {
        return valeur != null ? valeur.name() : null;
    }
}
