-- Rubrique « Coût » des actions (observation INStaD n° 6)
ALTER TABLE action ADD COLUMN IF NOT EXISTS source_financement VARCHAR(255);
ALTER TABLE action ADD COLUMN IF NOT EXISTS ligne_budgetaire VARCHAR(255);
ALTER TABLE action_audit ADD COLUMN IF NOT EXISTS source_financement VARCHAR(255);
ALTER TABLE action_audit ADD COLUMN IF NOT EXISTS ligne_budgetaire VARCHAR(255);
