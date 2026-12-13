package com.example.SIGR.repository;

import com.example.SIGR.entity.Action;
import com.example.SIGR.entity.PlanMitigation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ActionRepository extends JpaRepository<Action, String> {

    // ================= BUSINESS KEY =================
    Optional<Action> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByLibelle(String libelle);

    List<Action> findByPlanMitigation(PlanMitigation planMitigation);

    List<Action> findByCodeRisque(String codeRisque);

    List<Action> findByCodeRisqueIn(java.util.Collection<String> codesRisque);

    long countByCodeStartingWith(String prefixe);

    List<Action> findByCodeIn(java.util.Collection<String> codes);
}