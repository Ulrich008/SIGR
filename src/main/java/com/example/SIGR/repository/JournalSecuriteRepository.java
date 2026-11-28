package com.example.SIGR.repository;

import com.example.SIGR.entity.JournalSecurite;
import com.example.SIGR.entity.TypeEvenementSecurite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;

public interface JournalSecuriteRepository extends JpaRepository<JournalSecurite, String> {

    @Query("""
            SELECT j FROM JournalSecurite j
            WHERE (:codeMinistere IS NULL OR j.codeMinistere = :codeMinistere)
              AND (:matricule IS NULL OR j.matriculeCible = :matricule OR j.matriculeAuteur = :matricule)
              AND j.type IN :types
              AND j.date >= :depuis
            ORDER BY j.date DESC
            """)
    Page<JournalSecurite> rechercher(@Param("codeMinistere") String codeMinistere,
                                     @Param("matricule") String matricule,
                                     @Param("types") Collection<TypeEvenementSecurite> types,
                                     @Param("depuis") LocalDateTime depuis,
                                     Pageable pageable);
}
