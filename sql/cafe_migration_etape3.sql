-- À exécuter UNE fois si le schéma de l'étape 2 est déjà installé
ALTER TABLE VALIDEO_cafe_slots
  MODIFY guest VARCHAR(80) NULL COMMENT 'NULL = invité·e de la liste de la série ; vide = personne',
  ADD COLUMN token CHAR(32) NULL UNIQUE COMMENT 'jeton du lien d''invitation public',
  ADD COLUMN status ENUM('pending','confirmed','declined') NOT NULL DEFAULT 'pending';
