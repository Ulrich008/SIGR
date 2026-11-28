package com.example.SIGR.repository;

import com.example.SIGR.entity.ImageReferentiel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ImageReferentielRepository extends JpaRepository<ImageReferentiel, String> {

    Optional<ImageReferentiel> findByTypeAndCle(ImageReferentiel.Type type, String cle);

    /** Clés ayant une image, sans charger les contenus */
    @Query("SELECT i.cle FROM ImageReferentiel i WHERE i.type = :type")
    List<String> listerCles(@Param("type") ImageReferentiel.Type type);

    void deleteByTypeAndCle(ImageReferentiel.Type type, String cle);
}
