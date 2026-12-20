CREATE TABLE incidents (
  id VARCHAR(36) PRIMARY KEY,
  reporter_id VARCHAR(36) NOT NULL,
  trip_id VARCHAR(36) NOT NULL,
  category VARCHAR(30) NOT NULL,
  request_key VARCHAR(100) NOT NULL,
  incident_state VARCHAR(20) NOT NULL,
  created_at BIGINT NOT NULL,
  acknowledged_at BIGINT,
  UNIQUE (reporter_id, request_key),
  FOREIGN KEY (reporter_id) REFERENCES accounts(id),
  FOREIGN KEY (trip_id) REFERENCES trips(id)
);
CREATE INDEX incidents_state_idx ON incidents(incident_state, created_at);
