package com.example.SIGR.repository;

import com.example.SIGR.entity.Risque;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RisqueRepository extends JpaRepository<Risque, String> {

    boolean existsByCode(String code);

    Optional<Risque> findByCode(String code);

    java.util.List<Risque> findByCodeIn(java.util.Collection<String> codes);

    boolean existsByLibelleIgnoreCase(String libelle);

    boolean existsByLibelleIgnoreCaseAndCodeNot(String libelle, String code);

    Optional<Risque> findByLibelleIgnoreCase(String libelle);

    long countByProcessus_Unite_Code(String codeUnite);

    /** IGF 2.3 : périmètre d'un ministère pour la consolidation du CCI */
    java.util.List<Risque> findByProcessus_Unite_Ministere_Code(String codeMinistere);

    /** Risques entrés dans la cartographie définitive par un bloc de validation globale */
    java.util.List<Risque> findByCodeValidationGlobale(String codeValidationGlobale);

    /** DGI : nombre de risques rattachés à une catégorie */
    long countByCategorie_Code(String codeCategorie);
}
