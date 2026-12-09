-- Cafés du matin : séries récurrentes et invité·es choisi·es café par café
CREATE TABLE IF NOT EXISTS VALIDEO_cafe_series (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(60) NOT NULL,
  start_date DATE NOT NULL,
  start_time TIME NOT NULL,
  duration SMALLINT UNSIGNED NOT NULL DEFAULT 30,
  freq ENUM('none','weekly','biweekly','monthly') NOT NULL DEFAULT 'weekly',
  occurrences SMALLINT UNSIGNED NOT NULL DEFAULT 1,
  link VARCHAR(500) NOT NULL DEFAULT '',
  note TEXT NULL,
  guests TEXT NULL COMMENT 'JSON : liste ordonnée des graphistes',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS VALIDEO_cafe_slots (
  series_id INT UNSIGNED NOT NULL,
  slot_date DATE NOT NULL,
  guest VARCHAR(80) NULL COMMENT 'NULL = invité·e de la liste de la série ; vide = personne',
  token CHAR(32) NULL UNIQUE COMMENT 'jeton du lien d''invitation public',
  status ENUM('pending','confirmed','declined') NOT NULL DEFAULT 'pending',
  PRIMARY KEY (series_id, slot_date),
  CONSTRAINT fk_cafe_slots_series FOREIGN KEY (series_id)
    REFERENCES VALIDEO_cafe_series(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
