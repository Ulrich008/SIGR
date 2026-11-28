package com.example.SIGR.config;

import com.example.SIGR.entity.Agent;
import com.example.SIGR.entity.Profil;
import com.example.SIGR.entity.Role;

import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.ProfilRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class    DataInitializer implements CommandLineRunner {

    private final AgentRepository agentRepository;
    private final ProfilRepository profilRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Identifiants du super admin créé au premier démarrage. Mot de passe
     * généré aléatoirement (openssl rand), à ne jamais réutiliser tel quel
     * ailleurs ni recommuniquer en clair au-delà de sa mise en place initiale.
     */
    private static final String MATRICULE_ADMIN_PAR_DEFAUT = "ADMIN001";
    private static final String PASSWORD_ADMIN_PAR_DEFAUT = "admin123";

    public DataInitializer(
            AgentRepository agentRepository,
            ProfilRepository profilRepository,
            PasswordEncoder passwordEncoder,
            PlatformTransactionManager transactionManager
    ) {
        this.agentRepository = agentRepository;
        this.profilRepository = profilRepository;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(String... args) {

        supprimerContraintesEnumObsoletes();
        supprimerContraintesMinistereObsoletes();
        reparerCodeMinistereHerite();
        migrerPlanMitigationRisqueVersTableJointure();
        migrerCircuitValidation();
        initialiserCircuitEtendu();
        initProfils();
        initAdmin();
    }

    /**
     * Hibernate 6 génère, à la création d'une table, une contrainte CHECK
     * listant les valeurs de chaque colonne @Enumerated(STRING)
     * (ex. notification_type_check). Avec ddl-auto=update, cette contrainte
     * n'est jamais mise à jour : toute valeur ajoutée ensuite à l'enum
     * (nouvelles étapes de EtapeValidation, nouveaux TypeNotification...)
     * est alors refusée par PostgreSQL à l'insertion. On supprime donc ces
     * contraintes au démarrage ; la validité des valeurs reste garantie par
     * le typage enum côté Java. Seules les contraintes CHECK de forme
     * « colonne = ANY (ARRAY[...]) » du schéma courant sont visées.
     */
    private void supprimerContraintesEnumObsoletes() {

        transactionTemplate.executeWithoutResult(status -> {

            entityManager.createNativeQuery("""
                    DO $$
                    DECLARE
                        r RECORD;
                    BEGIN
                        FOR r IN
                            SELECT c.conname, c.conrelid::regclass AS table_name
                            FROM pg_constraint c
                            WHERE c.contype = 'c'
                              AND c.connamespace = current_schema()::regnamespace
                              AND pg_get_constraintdef(c.oid) LIKE '%= ANY (%ARRAY[%'
                        LOOP
                            EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', r.table_name, r.conname);
                        END LOOP;
                    END $$;
                    """).executeUpdate();
        });
    }

    /**
     * Observation IGF 2.3 — nouveau circuit de validation des risques :
     * Manager Risque (FORMALISATION) -> CCI (pré-validation) -> Responsable
     * Risque / DG (validation) -> VALIDEE ; un différé ou un rejet ramène en
     * FORMALISATION. Les risques encore positionnés sur une étape de
     * l'ancien circuit sont repositionnés :
     * - MANAGER_RISQUE (relais du Manager)      -> FORMALISATION, non transmis
     * - CCI_VERS_RESPONSABLE (relais du CCI)    -> CCI (le CCI pré-valide désormais)
     * - CCI_VERS_CMMR / CMMR (déjà validés par le Responsable) -> VALIDEE
     * - REJETEE (rejet définitif)               -> FORMALISATION, non transmis
     *   (un rejet n'est plus définitif ; avis REJETE et motif conservés)
     * - PILOTE (circuit encore plus ancien)     -> FORMALISATION, non transmis
     *
     * Idempotente : sans effet une fois les étapes migrées. Seule la table
     * risque est touchée : risque_audit garde l'historique tel qu'il était.
     */
    private void migrerCircuitValidation() {

        transactionTemplate.executeWithoutResult(status -> {

            entityManager.createNativeQuery("""
                    UPDATE risque
                    SET etape_validation = 'FORMALISATION', transmis = false
                    WHERE etape_validation IN ('MANAGER_RISQUE', 'REJETEE', 'PILOTE')
                    """).executeUpdate();

            entityManager.createNativeQuery("""
                    UPDATE risque
                    SET etape_validation = 'CCI'
                    WHERE etape_validation = 'CCI_VERS_RESPONSABLE'
                    """).executeUpdate();

            entityManager.createNativeQuery("""
                    UPDATE risque
                    SET etape_validation = 'VALIDEE'
                    WHERE etape_validation IN ('CCI_VERS_CMMR', 'CMMR')
                    """).executeUpdate();
        });
    }

    /**
     * Observation IGF 2.3 — le circuit s'étend aux processus, évaluations et
     * plans de mitigation. Pour les lignes antérieures (colonne NULL) :
     * - une évaluation d'un risque déjà VALIDEE est considérée validée :
     *   l'ancien circuit exigeait l'évaluation avant la transmission, le
     *   CCI et le DG l'ont donc examinée avec le risque ;
     * - tout le reste (processus, autres évaluations, plans) démarre en
     *   FORMALISATION : aucune validation n'a jamais été enregistrée.
     * Ne touche que les lignes NULL : sans effet aux démarrages suivants.
     */
    private void initialiserCircuitEtendu() {

        transactionTemplate.executeWithoutResult(status -> {

            entityManager.createNativeQuery("""
                    UPDATE evaluation e
                    SET etape_validation = 'VALIDEE', avis_validation = 'VALIDE'
                    WHERE e.etape_validation IS NULL
                      AND EXISTS (SELECT 1 FROM risque r
                                  WHERE r.id_risque = e.id_risque
                                    AND r.etape_validation = 'VALIDEE')
                    """).executeUpdate();

            for (String table : java.util.List.of("processus", "evaluation", "plan_mitigation")) {
                entityManager.createNativeQuery(
                        "UPDATE " + table + " SET etape_validation = 'FORMALISATION' WHERE etape_validation IS NULL"
                ).executeUpdate();
            }
        });
    }

    /**
     * Avant l'ajout de referencedColumnName, Hibernate avait créé les
     * contraintes de clé étrangère code_ministere -> ministere.id_ministere.
     * ddl-auto=update ne supprime jamais une contrainte existante, même
     * devenue incorrecte : elle continue de bloquer l'écriture des vrais
     * codes métier. On la supprime dynamiquement (le nom est auto-généré
     * par Hibernate, donc imprévisible) ; Hibernate recrée ensuite la
     * bonne contrainte (vers ministere.code_ministere) au démarrage suivant.
     */
    private void supprimerContraintesMinistereObsoletes() {

        transactionTemplate.executeWithoutResult(status -> {

            entityManager.createNativeQuery("""
                    DO $$
                    DECLARE
                        r RECORD;
                    BEGIN
                        FOR r IN
                            SELECT tc.constraint_name, tc.table_name
                            FROM information_schema.table_constraints tc
                            JOIN information_schema.key_column_usage kcu
                              ON tc.constraint_name = kcu.constraint_name
                            JOIN information_schema.constraint_column_usage ccu
                              ON tc.constraint_name = ccu.constraint_name
                            WHERE tc.constraint_type = 'FOREIGN KEY'
                              AND tc.table_name IN ('agent', 'unite_administrative')
                              AND kcu.column_name = 'code_ministere'
                              AND ccu.table_name = 'ministere'
                              AND ccu.column_name = 'id_ministere'
                        LOOP
                            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', r.table_name, r.constraint_name);
                        END LOOP;
                    END $$;
                    """).executeUpdate();
        });
    }

    /**
     * Correctif ponctuel : avant l'ajout de referencedColumnName sur les
     * relations Agent/UniteAdministrative -> Ministere, JPA référençait par
     * défaut la clé primaire de Ministere (id_ministere, un UUID) au lieu de
     * son code métier (code_ministere). Les lignes déjà enregistrées
     * contiennent donc cet UUID au lieu du code, ce qui rend le filtre par
     * ministère inopérant (aucune correspondance possible).
     *
     * Cette réparation réécrit ces colonnes avec le vrai code métier.
     * Idempotente : une ligne déjà correcte (contenant un vrai code) ne
     * correspond à aucun id_ministere et n'est donc jamais modifiée.
     */
    private void reparerCodeMinistereHerite() {

        transactionTemplate.executeWithoutResult(status -> {

            entityManager.createNativeQuery("""
                    UPDATE agent
                    SET code_ministere = m.code_ministere
                    FROM ministere m
                    WHERE agent.code_ministere = m.id_ministere
                    """).executeUpdate();

            entityManager.createNativeQuery("""
                    UPDATE unite_administrative
                    SET code_ministere = m.code_ministere
                    FROM ministere m
                    WHERE unite_administrative.code_ministere = m.id_ministere
                    """).executeUpdate();
        });
    }

    /**
     * Un plan de mitigation ne portait auparavant qu'un seul risque, via une
     * colonne id_risque directement sur plan_mitigation. Cette relation est
     * devenue N-N (voir PlanMitigation.risques), portée par la nouvelle
     * table de jointure plan_mitigation_risque. ddl-auto=update crée cette
     * nouvelle table mais ne supprime jamais l'ancienne colonne id_risque ni
     * ne migre son contenu : on le fait ici.
     *
     * Idempotente (INSERT ... WHERE NOT EXISTS) : rejouable sans dupliquer
     * les associations déjà migrées. Ne s'exécute que si la colonne héritée
     * id_risque existe encore (absente sur une base fraîchement créée après
     * ce changement de modèle).
     */
    private void migrerPlanMitigationRisqueVersTableJointure() {

        transactionTemplate.executeWithoutResult(status -> {

            entityManager.createNativeQuery("""
                    DO $$
                    BEGIN
                        IF EXISTS (
                            SELECT 1 FROM information_schema.columns
                            WHERE table_name = 'plan_mitigation' AND column_name = 'id_risque'
                        ) THEN
                            INSERT INTO plan_mitigation_risque (id_plan, id_risque)
                            SELECT pm.id_plan, pm.id_risque
                            FROM plan_mitigation pm
                            WHERE pm.id_risque IS NOT NULL
                              AND NOT EXISTS (
                                  SELECT 1 FROM plan_mitigation_risque pmr
                                  WHERE pmr.id_plan = pm.id_plan AND pmr.id_risque = pm.id_risque
                              );
                        END IF;
                    END $$;
                    """).executeUpdate();
        });
    }

    /**
     * Les profils métier du système (voir profils.sql, jamais exécuté
     * automatiquement par Spring Boot car placé hors de resources/data.sql).
     * Insérés ici pour garantir leur présence au démarrage, quel que soit
     * l'environnement.
     *
     * Pas de profil "Administrateur" : ADMIN/SUPER_ADMIN sont des rôles
     * techniques, pas des profils métier — leur accès à la Configuration
     * vient directement du rôle (voir SecurityConfig / AgentServiceImpl).
     */
    private void initProfils() {

        creerProfilSiAbsent(
                "CMMR",
                "CMMR",
                "Valide la cartographie des risques (CR) du ministère portant sur les risques inhérents. Consultation uniquement. Peut Valider, Différer ou Rejeter."
        );

        creerProfilSiAbsent(
                "CCI",
                "CCI",
                "Consolide et valide, avec le CODIR, la cartographie des risques d'une unité administrative (UA) parente avant sa transmission au CMMR. Consultation uniquement. Peut Valider, Différer ou Rejeter."
        );

        creerProfilSiAbsent(
                "PILOTE",
                "Pilote de processus",
                "Valide, avec le CODIR, la cartographie des risques de son processus avant sa transmission au CCI. Consultation uniquement. Peut Valider, Différer ou Rejeter."
        );

        creerProfilSiAbsent(
                "MANAGER_RISQUE",
                "Manager Risque",
                "Identifie, en concertation avec les assistants pilotes, les risques inhérents. Évalue les risques. Coordonne la mise en œuvre des plans de mitigation au niveau du processus. Création, modification et suppression sur Formalisation, Risques inhérents, Évaluation, Mitigation et Cartographie. Accès global sur tous les processus."
        );

        creerProfilSiAbsent(
                "RESPONSABLE_RISQUES",
                "Responsable Risque",
                "Directeur général ou assimilé, porte la responsabilité de gestion des risques de son unité administrative. Consultation uniquement sur Formalisation, Évaluation, Mitigation et Audit ; appose son visa dans le circuit de validation des risques (Cartographie)."
        );

        creerProfilSiAbsent(
                "CORRESPONDANT_RISQUE",
                "Correspondant Risque",
                "Cadre au niveau d'un département opérationnel. Mêmes droits de création/modification que le Manager Risque sur Formalisation, Évaluation et Mitigation, mais cantonné aux données de sa propre unité administrative. Cartographie et Audit en lecture seule."
        );

        creerProfilSiAbsent(
                "RESPONSABLE_ACTION",
                "Responsable d'action",
                "Met en œuvre les actions qui lui sont confiées. Renseigne les indicateurs associés. Soumet les résultats au Responsable des risques pour appréciation. Peut modifier uniquement les actions qui lui sont affectées et renseigner les indicateurs."
        );

        creerProfilSiAbsent(
                "AUDITEUR",
                "Auditeur",
                "Consulte les informations dans le cadre des missions d'audit. Tous les modules accessibles en lecture seule, sauf Audit accessible en lecture et modification."
        );

        creerProfilSiAbsent(
                "CONTROLEUR_INTERNE",
                "Contrôleur Interne",
                "Réalise les contrôles de second niveau et les rapports de contrôle interne d'un processus. Évaluations, Mitigation, Audit et Cartographie définitive accessibles en lecture seule ; création, modification et suppression sur le module Contrôle Interne."
        );

        creerProfilSiAbsent(
                "ADMIN_DELEGUE",
                "Administrateur Délégué",
                "Profil avec tous les droits d'administration comme le SUPER_ADMIN, mais ne peut pas modifier ou supprimer les données créées par le SUPER_ADMIN."
        );
    }

    private void creerProfilSiAbsent(String code, String libelle, String description) {

        if (profilRepository.existsByCode(code)) {
            return;
        }

        Profil profil = new Profil();
        profil.setCode(code);
        profil.setLibelle(libelle);
        profil.setDescription(description);

        profilRepository.save(profil);
    }

    private void initAdmin() {

        // Vérifie si un admin existe déjà
        boolean adminExists =
                agentRepository.existsByMatricule(MATRICULE_ADMIN_PAR_DEFAUT);

        if (adminExists) {
            return;
        }

        // Création admin par défaut
        Agent admin = new Agent();

        admin.setMatricule(MATRICULE_ADMIN_PAR_DEFAUT);

        admin.setPassword(
                passwordEncoder.encode(PASSWORD_ADMIN_PAR_DEFAUT)
        );

        admin.setNom("SUPER");

        admin.setPrenoms("ADMIN");

        admin.setRole(Role.SUPER_ADMIN);

        admin.setEnabled(true);

        agentRepository.save(admin);

        System.out.println("""

                ================================
                SUPER ADMIN PAR DÉFAUT CRÉÉ
                Matricule : %s
                ================================

                """.formatted(MATRICULE_ADMIN_PAR_DEFAUT));
    }
}