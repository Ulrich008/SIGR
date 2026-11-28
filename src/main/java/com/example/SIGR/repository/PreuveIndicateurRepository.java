package com.example.SIGR.repository;

import com.example.SIGR.dto.response.PreuveIndicateurResponse;
import com.example.SIGR.entity.IndicateurPerformance;
import com.example.SIGR.entity.PreuveIndicateur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PreuveIndicateurRepository extends JpaRepository<PreuveIndicateur, String> {

    /**
     * Liste les preuves d'un indicateur SANS charger le contenu binaire
     * (projection DTO), du plus récent au plus ancien.
     */
    @Query("""
            SELECT new com.example.SIGR.dto.response.PreuveIndicateurResponse(
                p.id, p.nomFichier, p.typeMime, p.taille, p.description, p.dateDepot,
                a.matricule, CONCAT(COALESCE(a.nom, ''), ' ', COALESCE(a.prenoms, '')))
            FROM PreuveIndicateur p
            LEFT JOIN p.deposePar a
            WHERE p.indicateur = :indicateur
            ORDER BY p.dateDepot DESC
            """)
    List<PreuveIndicateurResponse> listerMetadonnees(@Param("indicateur") IndicateurPerformance indicateur);

    /**
     * Preuves des indicateurs donnés (déjà restreints au périmètre de
     * l'utilisateur), avec leur contexte, sans le contenu binaire. Le plan
     * est celui de l'indicateur, ou à défaut celui de son action.
     */
    @Query("""
            SELECT new com.example.SIGR.dto.response.PreuveIndicateurDetailResponse(
                p.id, p.nomFichier, p.typeMime, p.taille, p.description, p.dateDepot,
                a.matricule, CONCAT(COALESCE(a.nom, ''), ' ', COALESCE(a.prenoms, '')),
                i.code, i.libelle, pr.code, pr.libelle,
                COALESCE(pl.code, apl.code), COALESCE(pl.libelle, apl.libelle),
                ac.code, ac.libelle)
            FROM PreuveIndicateur p
            JOIN p.indicateur i
            LEFT JOIN i.processus pr
            LEFT JOIN i.planMitigation pl
            LEFT JOIN i.action ac
            LEFT JOIN ac.planMitigation apl
            LEFT JOIN p.deposePar a
            WHERE i IN :indicateurs
            ORDER BY p.dateDepot DESC
            """)
    List<com.example.SIGR.dto.response.PreuveIndicateurDetailResponse> listerAvecContexte(
            @Param("indicateurs") java.util.Collection<IndicateurPerformance> indicateurs);

    Optional<PreuveIndicateur> findByIdAndIndicateur(String id, IndicateurPerformance indicateur);

    @Modifying
    @Query("DELETE FROM PreuveIndicateur p WHERE p.indicateur = :indicateur")
    void supprimerParIndicateur(@Param("indicateur") IndicateurPerformance indicateur);
}
