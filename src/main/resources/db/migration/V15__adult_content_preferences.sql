ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS show_adult_content boolean NOT NULL DEFAULT false;
ALTER TABLE catalog_media ADD COLUMN IF NOT EXISTS adult_content boolean;
-- Existing titles with a known adult genre are classified immediately. The rest are hidden until verified.
UPDATE catalog_media SET adult_content = true
WHERE adult_content IS NULL AND (genres ~* '(^|\|)[[:space:]]*Hentai[[:space:]]*(\||$)');
ALTER TABLE catalog_submissions ADD COLUMN IF NOT EXISTS adult_content boolean NOT NULL DEFAULT false;
