package com.example.SIGR.repository;

import com.example.SIGR.dto.response.PiecePartageResponse;
import com.example.SIGR.entity.PiecePartageEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PiecePartageEvaluationRepository extends JpaRepository<PiecePartageEvaluation, String> {

    /** Pièces de plusieurs partages, sans charger leur contenu */
    @Query("""
            select new com.example.SIGR.dto.response.PiecePartageResponse(
                p.id, p.partage.code, p.nomFichier, p.typeMime, p.taille)
            from PiecePartageEvaluation p
            where p.partage.code in :codes
            order by p.dateDepot, p.nomFichier
            """)
    List<PiecePartageResponse> listerMetadonnees(@Param("codes") Collection<String> codesPartage);

    Optional<PiecePartageEvaluation> findByIdAndPartage_Code(String id, String codePartage);
}
