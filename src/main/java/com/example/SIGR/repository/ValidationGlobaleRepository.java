package com.example.SIGR.repository;

import com.example.SIGR.entity.EtapeBloc;
import com.example.SIGR.entity.ValidationGlobale;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ValidationGlobaleRepository extends JpaRepository<ValidationGlobale, String> {

    Optional<ValidationGlobale> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByMinistere_CodeAndEtapeNot(String codeMinistere, EtapeBloc etape);

    long countByMinistere_Code(String codeMinistere);

    List<ValidationGlobale> findAllByOrderByCreatedAtDesc();
}
