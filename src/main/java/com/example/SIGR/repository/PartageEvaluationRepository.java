package com.example.SIGR.repository;

import com.example.SIGR.entity.PartageEvaluation;
import com.example.SIGR.entity.StatutPartage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PartageEvaluationRepository extends JpaRepository<PartageEvaluation, String> {

    Optional<PartageEvaluation> findByCode(String code);

    boolean existsByCode(String code);

    List<PartageEvaluation> findByEvaluation_CodeOrderByDatePartageDesc(String codeEvaluation);

    /** Partages reçus par une structure */
    List<PartageEvaluation> findByUniteDestinataire_CodeOrderByDatePartageDesc(String codeUnite);

    /** Partages reçus par les structures d'un ministère */
    List<PartageEvaluation> findByUniteDestinataire_Ministere_CodeOrderByDatePartageDesc(String codeMinistere);

    /** Partages envoyés par les structures d'un ministère */
    List<PartageEvaluation> findByUniteOrigine_Ministere_CodeOrderByDatePartageDesc(String codeMinistere);

    /** Partages envoyés par une structure */
    List<PartageEvaluation> findByUniteOrigine_CodeOrderByDatePartageDesc(String codeUnite);

    List<PartageEvaluation> findAllByOrderByDatePartageDesc();

    boolean existsByEvaluation_CodeAndUniteDestinataire_CodeAndStatutIn(String codeEvaluation, String codeUnite, List<StatutPartage> statuts);
}
