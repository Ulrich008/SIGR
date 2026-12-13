package com.example.SIGR.repository;

import com.example.SIGR.entity.CampagneActualisation;
import com.example.SIGR.entity.CampagneVersionLigne;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CampagneVersionLigneRepository extends JpaRepository<CampagneVersionLigne, String> {

    List<CampagneVersionLigne> findByCampagneOrderByOrdreAsc(CampagneActualisation campagne);
}
