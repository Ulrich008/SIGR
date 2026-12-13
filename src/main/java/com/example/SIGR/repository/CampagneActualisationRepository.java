package com.example.SIGR.repository;

import com.example.SIGR.entity.CampagneActualisation;
import com.example.SIGR.entity.StatutCampagne;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CampagneActualisationRepository extends JpaRepository<CampagneActualisation, String> {

    Optional<CampagneActualisation> findByCode(String code);

    List<CampagneActualisation> findAllByOrderByAnneeDescSemestreDesc();

    boolean existsByMinistere_CodeAndAnneeAndSemestre(String codeMinistere, Integer annee, Integer semestre);

    boolean existsByMinistere_CodeAndStatut(String codeMinistere, StatutCampagne statut);

    List<CampagneActualisation> findByStatut(StatutCampagne statut);
}
