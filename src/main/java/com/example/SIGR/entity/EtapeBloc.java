package com.example.SIGR.entity;

/**
 * Étapes de la validation globale du bloc (IGF 2.3) :
 *
 *   CONSOLIDATION (CCI) -[transmet]-> DG (Responsable Risque)
 *   -[valide = envoie le bloc]-> CMMR (SGM, président du CMMR)
 *   -[valide]-> VALIDEE (validation finale)
 *
 * Différer ou Rejeter (DG ou CMMR, motif obligatoire) ramène le bloc en
 * CONSOLIDATION chez le CCI.
 */
public enum EtapeBloc {
    CONSOLIDATION,
    DG,
    CMMR,
    VALIDEE
}
