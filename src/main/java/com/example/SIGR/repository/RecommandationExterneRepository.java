package com.example.SIGR.repository;

import com.example.SIGR.entity.RecommandationExterne;
import com.example.SIGR.entity.SourceRecommandation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecommandationExterneRepository extends JpaRepository<RecommandationExterne, String> {

    Optional<RecommandationExterne> findByCode(String code);

    boolean existsByCode(String code);

    long countBySource(SourceRecommandation source);

    List<RecommandationExterne> findBySourceOrderByCreatedAtDesc(SourceRecommandation source);

    List<RecommandationExterne> findAllByOrderByCreatedAtDesc();
}
