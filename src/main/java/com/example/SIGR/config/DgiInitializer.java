package com.example.SIGR.config;

import com.example.SIGR.services.CategorieRisqueService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Initialisations liées aux commentaires de la DGI, exécutées une fois le
 * schéma mis à jour par Hibernate.
 */
@Component
public class DgiInitializer {

    private static final Logger log = LoggerFactory.getLogger(DgiInitializer.class);

    private final CategorieRisqueService categorieRisqueService;
    private final JdbcTemplate jdbc;

    public DgiInitializer(CategorieRisqueService categorieRisqueService, JdbcTemplate jdbc) {
        this.categorieRisqueService = categorieRisqueService;
        this.jdbc = jdbc;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initialiser() {
        // ddl-auto=update n'agrandit pas une colonne existante : plusieurs
        // finalités par risque demandent plus que les 500 caractères d'origine.
        executer("ALTER TABLE risque ALTER COLUMN finalite TYPE varchar(2000)");
        executer("ALTER TABLE risque_aud ALTER COLUMN finalite TYPE varchar(2000)");
        // Plan de mitigation généré à partir des actions : une action peut
        // désormais exister sans plan (ddl-auto ne lève pas un NOT NULL).
        executer("ALTER TABLE action ALTER COLUMN id_plan DROP NOT NULL");
        // Cartographie définitive = risques validés par le CMMR. Les risques
        // existants (colonne ajoutée à vide) le deviennent si leur ministère
        // a déjà un bloc global validé par le CMMR et qu'ils sont validés.
        executer("""
                UPDATE risque r SET definitif = (
                    r.etape_validation = 'VALIDEE' AND EXISTS (
                        SELECT 1 FROM processus p
                        JOIN unite_administrative ua ON ua.id_unite = p.id_unite
                        JOIN validation_globale vg ON vg.code_ministere = ua.code_ministere AND vg.etape = 'VALIDEE'
                        WHERE p.code_processus = r.code_processus))
                WHERE r.definitif IS NULL
                """);
        try {
            categorieRisqueService.initialiser();
        } catch (RuntimeException e) {
            log.error("Initialisation des catégories de risques impossible", e);
        }
    }

    private void executer(String sql) {
        try {
            jdbc.execute(sql);
        } catch (RuntimeException e) {
            log.debug("Migration ignorée ({}) : {}", sql, e.getMessage());
        }
    }
}
