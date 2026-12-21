CREATE TABLE schedule_import_batches (
  digest VARCHAR(64) PRIMARY KEY,
  row_count INT NOT NULL,
  actor_id VARCHAR(36) NOT NULL,
  created_at BIGINT NOT NULL
);
CREATE TABLE schedule_import_rows (
  digest VARCHAR(64) PRIMARY KEY,
  trip_id VARCHAR(36) NOT NULL,
  FOREIGN KEY (trip_id) REFERENCES trips(id)
);
CREATE TABLE schedule_import_lock (
  id INT PRIMARY KEY
);
INSERT INTO schedule_import_lock(id) VALUES (1);
