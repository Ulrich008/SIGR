package com.example.SIGR.dto.response;

import com.example.SIGR.entity.AvisRisque;
import com.example.SIGR.entity.EtapeBloc;

import java.time.LocalDateTime;
import java.util.List;

/** Bloc consolidé (IGF 2.3) et, tant qu'il est en consolidation, son état d'avancement */
public class ValidationGlobaleResponse {

    public String id;
    public String code;
    public String libelle;
    public Integer annee;
    public String codeMinistere;
    public String nomMinistere;
    public EtapeBloc etape;
    public AvisRisque avis;
    public String motif;
    public String emetteurAvis;
    public LocalDateTime dateDerniereEtape;
    public LocalDateTime dateCreation;

    /** Contenu figé lors de la transmission au DG */
    public Integer nbProcessus;
    public Integer nbRisques;
    public Integer nbEvaluations;
    public Integer nbPlans;

    /** État actuel de la consolidation (recalculé à chaque lecture) */
    public EtatConsolidationResponse consolidation;

    public static class EtatConsolidationResponse {
        public List<CompteurElement> compteurs;
        /** Éléments qui empêchent la transmission au DG */
        public List<ElementBloquant> elementsBloquants;
        public boolean complet;
    }

    public static class CompteurElement {
        public String type;
        public String libelleType;
        public int total;
        public int valides;

        public CompteurElement(String type, String libelleType, int total, int valides) {
            this.type = type;
            this.libelleType = libelleType;
            this.total = total;
            this.valides = valides;
        }
    }

    public static class ElementBloquant {
        public String type;
        public String code;
        public String libelle;
        /** Étape actuelle, ou raison du blocage (ex. "NON_EVALUE") */
        public String etape;

        public ElementBloquant(String type, String code, String libelle, String etape) {
            this.type = type;
            this.code = code;
            this.libelle = libelle;
            this.etape = etape;
        }
    }
}
