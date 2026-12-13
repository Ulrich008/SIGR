-- Notifications (événements) et alertes (action attendue non faite au-delà
-- du délai, 72 h par défaut) : deux catégories distinctes.
-- Colonnes créées par Hibernate (ddl-auto=update) ; catégorie des lignes
-- existantes renseignée au démarrage par NotificationCategorieInitializer.
ALTER TABLE notification ADD COLUMN IF NOT EXISTS categorie VARCHAR(20);
ALTER TABLE risque ADD COLUMN IF NOT EXISTS date_derniere_etape TIMESTAMP;
ALTER TABLE risque_audit ADD COLUMN IF NOT EXISTS date_derniere_etape TIMESTAMP;
