-- INStaD n° 4 : campagnes semestrielles d'actualisation de la cartographie
-- (tables créées par Hibernate, ddl-auto=update ; script fourni pour référence)
CREATE TABLE IF NOT EXISTS campagne_note (
    id_note  VARCHAR(255) PRIMARY KEY,
    contenu  BYTEA NOT NULL
);

CREATE TABLE IF NOT EXISTS campagne_actualisation (
    id_campagne       VARCHAR(255) PRIMARY KEY,
    code              VARCHAR(60)  NOT NULL UNIQUE,
    code_ministere    VARCHAR(50)  NOT NULL REFERENCES ministere (code_ministere),
    annee             INTEGER      NOT NULL,
    semestre          INTEGER      NOT NULL,
    date_lancement    DATE         NOT NULL,
    date_limite       DATE         NOT NULL,
    instructions      VARCHAR(2000),
    statut            VARCHAR(20)  NOT NULL,
    note_reference    VARCHAR(100),
    note_nom_fichier  VARCHAR(255) NOT NULL,
    note_type_mime    VARCHAR(150) NOT NULL,
    note_taille       BIGINT       NOT NULL,
    id_note           VARCHAR(255) NOT NULL UNIQUE REFERENCES campagne_note (id_note),
    date_cloture      TIMESTAMP,
    cloture_par       VARCHAR(50),
    created_at        TIMESTAMP,
    created_by        VARCHAR(255),
    updated_at        TIMESTAMP,
    updated_by        VARCHAR(255),
    UNIQUE (code_ministere, annee, semestre)
);

-- Version figée de la cartographie à la clôture de la campagne
CREATE TABLE IF NOT EXISTS campagne_version_ligne (
    id_ligne           VARCHAR(255) PRIMARY KEY,
    id_campagne        VARCHAR(255) NOT NULL REFERENCES campagne_actualisation (id_campagne),
    ordre              INTEGER      NOT NULL,
    code_risque        VARCHAR(50)  NOT NULL,
    libelle_risque     VARCHAR(500),
    code_processus     VARCHAR(50),
    libelle_processus  VARCHAR(500),
    code_unite         VARCHAR(50),
    libelle_unite      VARCHAR(255),
    proprietaire       VARCHAR(255),
    date_evaluation    DATE,
    score_inherent     INTEGER,
    score_residuel     INTEGER,
    criticite          VARCHAR(30),
    actualise          BOOLEAN      NOT NULL
);
