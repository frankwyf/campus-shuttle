CREATE TABLE stop_aliases (
  stop_id VARCHAR(36) NOT NULL,
  language VARCHAR(5) NOT NULL,
  alias VARCHAR(100) NOT NULL,
  PRIMARY KEY (stop_id, language, alias),
  FOREIGN KEY (stop_id) REFERENCES stops(id)
);
