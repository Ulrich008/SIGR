package com.example.SIGR.repository;

import com.example.SIGR.entity.Agent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AgentRepository extends JpaRepository<Agent, String> {

    /**
     * Vérifie si un agent existe par son matricule métier
     */
    boolean existsByMatricule(String matricule);

    /**
     * Recherche un agent par son matricule métier
     */
    Optional<Agent> findByMatricule(String matricule);

    /**
     * Code du ministère de l'agent, en requête SQL native pour ne JAMAIS
     * être soumis au filtre Hibernate "ministereFilter" (contrairement à
     * findByMatricule, une requête dérivée JPQL qui, elle, respecte tout
     * filtre actif sur la session courante). Sert uniquement à déterminer
     * le ministère de l'utilisateur connecté — une opération qui ne doit
     * jamais dépendre d'un filtre lui-même basé sur ce ministère, sous
     * peine de blocage auto-référentiel permanent.
     */
    @Query(value = "SELECT code_ministere FROM agent WHERE matricule_agent = :matricule", nativeQuery = true)
    String findCodeMinistereByMatricule(@Param("matricule") String matricule);

    /**
     * Code (métier) de l'unité administrative de l'agent, en requête SQL
     * native pour les mêmes raisons que findCodeMinistereByMatricule
     * ci-dessus. Sert à restreindre la liste des agents visibles par un
     * AGENT (profil métier) à sa propre unité administrative.
     */
    @Query(value = "SELECT ua.code_unite FROM agent a JOIN unite_administrative ua ON ua.id_unite = a.id_unite " +
            "WHERE a.matricule_agent = :matricule", nativeQuery = true)
    String findCodeUniteByMatricule(@Param("matricule") String matricule);

    /**
     * Vérifie si un agent existe par son NPI
     */
    boolean existsByNpi(String npi);

    /**
     * Un autre agent utilise-t-il déjà ce NPI ? Tous ministères confondus
     * (requête native : le filtre Hibernate par ministère ne s'applique pas),
     * espaces ignorés. matriculeExclu = l'agent modifié ('' à la création).
     */
    @Query(value = "SELECT COUNT(*) > 0 FROM agent a " +
            "WHERE upper(replace(a.numeronpi_agent, ' ', '')) = upper(replace(:npi, ' ', '')) " +
            "AND a.matricule_agent <> :matriculeExclu", nativeQuery = true)
    boolean existsNpiAutreAgent(@Param("npi") String npi,
                                @Param("matriculeExclu") String matriculeExclu);

    /**
     * Un autre agent porte-t-il déjà ces nom + prénoms ? Comparaison insensible
     * à la casse, aux accents et aux espaces superflus, tous ministères confondus (requête
     * native : le filtre Hibernate par ministère ne s'applique pas).
     * matriculeExclu = l'agent en cours de modification ('' à la création).
     */
    @Query(value = "SELECT COUNT(*) > 0 FROM agent a " +
            "WHERE translate(lower(regexp_replace(trim(a.nom_agent), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') = translate(lower(regexp_replace(trim(:nom), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') " +
            "AND translate(lower(regexp_replace(trim(a.prenoms_agent), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') = translate(lower(regexp_replace(trim(:prenoms), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') " +
            "AND a.matricule_agent <> :matriculeExclu " +
            // même NPI = même personne (cumul / changement de ministère) : pas un homonyme
            "AND upper(replace(coalesce(a.numeronpi_agent, ''), ' ', '')) <> upper(replace(:npi, ' ', ''))", nativeQuery = true)
    boolean existsHomonyme(@Param("nom") String nom,
                           @Param("prenoms") String prenoms,
                           @Param("matriculeExclu") String matriculeExclu,
                           @Param("npi") String npi);

    /**
     * Comptes non révoqués portant ce NPI, tous ministères confondus :
     * [matricule, code ministère, nom ministère, code unité, libellé unité, NPI].
     */
    @Query(value = "SELECT a.matricule_agent, m.code_ministere, m.nom_ministere, ua.code_unite, ua.libelle_unite, a.numeronpi_agent " +
            "FROM agent a " +
            "LEFT JOIN ministere m ON m.code_ministere = a.code_ministere " +
            "LEFT JOIN unite_administrative ua ON ua.id_unite = a.id_unite " +
            "WHERE upper(replace(a.numeronpi_agent, ' ', '')) = upper(replace(:npi, ' ', '')) " +
            "AND coalesce(a.revoque, false) = false", nativeQuery = true)
    List<Object[]> findAffectationsActivesParNpi(@Param("npi") String npi);

    /**
     * Comptes non révoqués portant ces nom + prénoms (casse, accents et espaces
     * ignorés), tous ministères confondus — mêmes colonnes que ci-dessus.
     */
    @Query(value = "SELECT a.matricule_agent, m.code_ministere, m.nom_ministere, ua.code_unite, ua.libelle_unite, a.numeronpi_agent " +
            "FROM agent a " +
            "LEFT JOIN ministere m ON m.code_ministere = a.code_ministere " +
            "LEFT JOIN unite_administrative ua ON ua.id_unite = a.id_unite " +
            "WHERE translate(lower(regexp_replace(trim(a.nom_agent), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') = translate(lower(regexp_replace(trim(:nom), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') " +
            "AND translate(lower(regexp_replace(trim(a.prenoms_agent), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') = translate(lower(regexp_replace(trim(:prenoms), '\\s+', ' ', 'g')), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy') " +
            "AND coalesce(a.revoque, false) = false", nativeQuery = true)
    List<Object[]> findAffectationsActivesParNomPrenoms(@Param("nom") String nom, @Param("prenoms") String prenoms);

    /**
     * Fin d'affectation : révocation d'un compte, en SQL natif car il peut
     * appartenir à un autre ministère que celui de l'utilisateur connecté.
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query(value = "UPDATE agent SET enabled_agent = false, revoque = true, date_statut = now(), " +
            "motif_statut = :motif WHERE matricule_agent = :matricule", nativeQuery = true)
    int revoquerSansFiltre(@Param("matricule") String matricule, @Param("motif") String motif);

    /**
     * Recherche un agent par son NPI
     */
    Optional<Agent> findByNpi(String npi);

    /**
     * Nombre d'agents d'un profil donné dans une unité administrative
     * donnée : sert de base à la séquence du matricule généré pour
     * les profils métier (RR_, Pt_, CCI_, CMMR_, Au_).
     */
    long countByProfil_CodeAndUnite_Code(String codeProfil, String codeUnite);

    /**
     * Résout les destinataires d'une notification ciblée par rôle/étape :
     * tous les agents actifs d'un ministère donné rattachés à un profil
     * métier donné (MANAGER_RISQUE, PILOTE, CCI, CMMR, RESPONSABLE_ACTION...).
     * Ignore les comptes désactivés (enabled=false) — inutile de notifier
     * un agent qui ne peut plus se connecter.
     */
    List<Agent> findByMinistere_CodeAndProfil_CodeAndEnabledTrue(String codeMinistere, String codeProfil);

    /** Agents actifs d'une unité administrative (partage d'évaluation) */
    List<Agent> findByUnite_CodeAndEnabledTrue(String codeUnite);
}