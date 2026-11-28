package com.example.SIGR.repository;

import com.example.SIGR.entity.CategorieRisque;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategorieRisqueRepository extends JpaRepository<CategorieRisque, String> {

    Optional<CategorieRisque> findByCode(String code);

    boolean existsByCode(String code);

    /** Catégories communes + celles du ministère donné */
    @Query("SELECT c FROM CategorieRisque c WHERE c.ministere IS NULL OR c.ministere.code = :codeMinistere ORDER BY c.libelle")
    List<CategorieRisque> findVisibles(@Param("codeMinistere") String codeMinistere);

    List<CategorieRisque> findAllByOrderByLibelleAsc();
}
