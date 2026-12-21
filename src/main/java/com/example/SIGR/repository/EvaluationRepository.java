package com.example.SIGR.repository;

import com.example.SIGR.dto.response.CartographieRisqueDetailResponse;
import com.example.SIGR.entity.Evaluation;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EvaluationRepository extends JpaRepository<Evaluation, String> {

    // ================= EXISTANT =================

    Optional<Evaluation> findByCode(String code);

    /** Dernière évaluation d'un risque (API externe SIGCRAI) */
    Optional<Evaluation> findFirstByRisqueOrderByCreatedAtDesc(com.example.SIGR.entity.Risque risque);

    /** Dernière évaluation (la plus récente) de chacun des risques donnés */
    @Query("""
        SELECT e FROM Evaluation e
        WHERE e.risque.code IN :codes
          AND e.createdAt = (SELECT MAX(e2.createdAt) FROM Evaluation e2 WHERE e2.risque = e.risque)
        """)
    List<Evaluation> findDernieresParCodesRisques(@Param("codes") java.util.Collection<String> codes);

    boolean existsByCode(String code);

    boolean existsByRisque_Code(String codeRisque);

    long countByRisque_Processus_Unite_Code(String codeUnite);

    // ================= CARTOGRAPHIE DETAILLEE =================
    @Query("""
    SELECT new com.example.SIGR.dto.response.CartographieRisqueDetailResponse(

        r.code,
        r.libelle,
        r.typeRisque,
        r.statut,
        r.dateIdentification,

        p.code,
        p.libelle,
        ua.libelle,

        r.causeProbable,
        r.consequenceProbable,

        e.impactInherent,
        e.probabiliteInherente,
        CAST((e.impactInherent * e.probabiliteInherente) AS integer),

        e.protection,
        e.prevention,
        CAST((e.impactInherent - e.protection) AS integer),
        CAST((e.probabiliteInherente - e.prevention) AS integer),
        CAST(((e.impactInherent - e.protection) * (e.probabiliteInherente - e.prevention)) AS integer),

        CASE
            WHEN e.rangPriorite = 1 THEN '1-Zone d''observation (Actions non nécessaires - Réévaluation périodique)'
            WHEN e.rangPriorite = 2 THEN '2- Zone d''amélioration (Actions de remédiation à moyen terme)'
            WHEN e.rangPriorite = 3 THEN '3 -Zone d''audit et de traitement des risques prioritaires (Actions de remédiation immédiates)'
            ELSE 'Zone d''observation (Actions non nécessaires - Réévaluation périodique)'
        END,

        e.controleExistants,
        e.controleInexistants,
        e.dejaSurvenu,

        e.recommandation,
        e.dateDebut,
        e.dateFin,
        r.bonnesPratiques,

        ag.nom,

        cat.code,
        cat.libelle,

        r.strategieRisque

    )
    FROM Evaluation e
    JOIN e.risque r
    JOIN r.processus p
    JOIN p.unite ua
    LEFT JOIN e.evaluePar ag
    LEFT JOIN r.categorie cat
    WHERE (:annee IS NULL OR YEAR(r.dateIdentification) = :annee)
    AND r.definitif = true
    AND (e.createdAt = (SELECT MAX(e2.createdAt) FROM Evaluation e2 WHERE e2.risque = r)
         OR (e.createdAt IS NULL AND NOT EXISTS
             (SELECT 1 FROM Evaluation e3 WHERE e3.risque = r AND e3.createdAt IS NOT NULL)))
    ORDER BY
        ((e.impactInherent - e.protection) * (e.probabiliteInherente - e.prevention)) DESC,
        (e.impactInherent * e.probabiliteInherente) DESC,
        r.code ASC
""")

    List<CartographieRisqueDetailResponse> findCartographieRisquesDetail(@Param("annee") Integer annee);

    @Query("""
    SELECT new com.example.SIGR.dto.response.CartographieRisqueDetailResponse(

        r.code,
        r.libelle,
        r.typeRisque,
        r.statut,
        r.dateIdentification,

        p.code,
        p.libelle,
        ua.libelle,

        r.causeProbable,
        r.consequenceProbable,

        e.impactInherent,
        e.probabiliteInherente,
        CAST((e.impactInherent * e.probabiliteInherente) AS integer),

        e.protection,
        e.prevention,
        CAST((e.impactInherent - e.protection) AS integer),
        CAST((e.probabiliteInherente - e.prevention) AS integer),
        CAST(((e.impactInherent - e.protection) * (e.probabiliteInherente - e.prevention)) AS integer),

        CASE
            WHEN e.rangPriorite = 1 THEN '1-Zone d''observation (Actions non nécessaires - Réévaluation périodique)'
            WHEN e.rangPriorite = 2 THEN '2- Zone d''amélioration (Actions de remédiation à moyen terme)'
            WHEN e.rangPriorite = 3 THEN '3 -Zone d''audit et de traitement des risques prioritaires (Actions de remédiation immédiates)'
            ELSE 'Zone d''observation (Actions non nécessaires - Réévaluation périodique)'
        END,

        e.controleExistants,
        e.controleInexistants,
        e.dejaSurvenu,

        e.recommandation,
        e.dateDebut,
        e.dateFin,
        r.bonnesPratiques,

        ag.nom,

        cat.code,
        cat.libelle,

        r.strategieRisque

    )
    FROM Evaluation e
    JOIN e.risque r
    JOIN r.processus p
    JOIN p.unite ua
    LEFT JOIN e.evaluePar ag
    LEFT JOIN r.categorie cat
    WHERE ua.code IN :codesUnites
    AND (:annee IS NULL OR YEAR(r.dateIdentification) = :annee)
    AND r.definitif = true
    AND (e.createdAt = (SELECT MAX(e2.createdAt) FROM Evaluation e2 WHERE e2.risque = r)
         OR (e.createdAt IS NULL AND NOT EXISTS
             (SELECT 1 FROM Evaluation e3 WHERE e3.risque = r AND e3.createdAt IS NOT NULL)))
    ORDER BY
        ((e.impactInherent - e.protection) * (e.probabiliteInherente - e.prevention)) DESC,
        (e.impactInherent * e.probabiliteInherente) DESC,
        r.code ASC
""")

    /** Cartographie définitive d'un ensemble d'UA (une UA et ses sous-unités) */
    List<CartographieRisqueDetailResponse> findCartographieRisquesDetailByUnite(
            @Param("codesUnites") java.util.Collection<String> codesUnites,
            @Param("annee") Integer annee
    );

    // ================= OPTIONNEL =================

    @Query("""
        SELECT e
        FROM Evaluation e
        JOIN FETCH e.risque r
        JOIN FETCH r.processus p
        JOIN FETCH p.unite ua
        WHERE r.cartographie.id = :idCartographie
    """)
    List<Evaluation> findByCartographie(@Param("idCartographie") String idCartographie);

    /** Évaluations d'un risque (requête dérivée : les filtres ministère / UA s'appliquent) */
    List<Evaluation> findByRisque_Code(String codeRisque);
}