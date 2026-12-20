CREATE TABLE accounts (
  id VARCHAR(36) PRIMARY KEY,
  username VARCHAR(80) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  account_role VARCHAR(20) NOT NULL
);
CREATE TABLE sessions (
  token_hash VARCHAR(64) PRIMARY KEY,
  account_id VARCHAR(36) NOT NULL,
  expires_at BIGINT NOT NULL,
  FOREIGN KEY (account_id) REFERENCES accounts(id)
);
CREATE TABLE stops (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(100) NOT NULL
);
CREATE TABLE trips (
  id VARCHAR(36) PRIMARY KEY,
  origin_id VARCHAR(36) NOT NULL,
  destination_id VARCHAR(36) NOT NULL,
  departure BIGINT NOT NULL,
  arrival BIGINT NOT NULL,
  capacity INT NOT NULL,
  vehicle VARCHAR(80) NOT NULL,
  CHECK (arrival > departure),
  CHECK (capacity > 0 AND capacity <= 100),
  FOREIGN KEY (origin_id) REFERENCES stops(id),
  FOREIGN KEY (destination_id) REFERENCES stops(id)
);
CREATE TABLE bookings (
  id VARCHAR(36) PRIMARY KEY,
  account_id VARCHAR(36) NOT NULL,
  trip_id VARCHAR(36) NOT NULL,
  seat_number INT NOT NULL,
  booking_state VARCHAR(20) NOT NULL,
  request_key VARCHAR(100) NOT NULL,
  ticket_hash VARCHAR(64) UNIQUE,
  ticket_expires BIGINT,
  UNIQUE (account_id, request_key),
  FOREIGN KEY (account_id) REFERENCES accounts(id),
  FOREIGN KEY (trip_id) REFERENCES trips(id)
);
CREATE TABLE seat_claims (
  trip_id VARCHAR(36) NOT NULL,
  seat_number INT NOT NULL,
  booking_id VARCHAR(36) NOT NULL UNIQUE,
  PRIMARY KEY (trip_id, seat_number),
  FOREIGN KEY (trip_id) REFERENCES trips(id),
  FOREIGN KEY (booking_id) REFERENCES bookings(id)
);
CREATE TABLE observer_grants (
  observer_id VARCHAR(36) NOT NULL,
  passenger_id VARCHAR(36) NOT NULL,
  expires_at BIGINT NOT NULL,
  revoked INT NOT NULL DEFAULT 0,
  PRIMARY KEY (observer_id, passenger_id),
  FOREIGN KEY (observer_id) REFERENCES accounts(id),
  FOREIGN KEY (passenger_id) REFERENCES accounts(id)
);
CREATE TABLE notices (
  id VARCHAR(36) PRIMARY KEY,
  body VARCHAR(500) NOT NULL,
  created_at BIGINT NOT NULL
);
CREATE TABLE telemetry (
  trip_id VARCHAR(36) PRIMARY KEY,
  observed_at BIGINT NOT NULL,
  delay_seconds INT NOT NULL,
  FOREIGN KEY (trip_id) REFERENCES trips(id)
);
CREATE TABLE inspector_assignments (
  inspector_id VARCHAR(36) NOT NULL,
  trip_id VARCHAR(36) NOT NULL,
  PRIMARY KEY (inspector_id, trip_id),
  FOREIGN KEY (inspector_id) REFERENCES accounts(id),
  FOREIGN KEY (trip_id) REFERENCES trips(id)
);
CREATE TABLE footpaths (
  origin_id VARCHAR(36) NOT NULL,
  destination_id VARCHAR(36) NOT NULL,
  seconds INT NOT NULL CHECK (seconds > 0),
  PRIMARY KEY (origin_id, destination_id),
  FOREIGN KEY (origin_id) REFERENCES stops(id),
  FOREIGN KEY (destination_id) REFERENCES stops(id)
);
CREATE TABLE audit_events (
  id VARCHAR(36) PRIMARY KEY,
  actor_id VARCHAR(36) NOT NULL,
  event_type VARCHAR(50) NOT NULL,
  resource_id VARCHAR(36) NOT NULL,
  created_at BIGINT NOT NULL
);
CREATE INDEX trips_departure_idx ON trips(departure);
CREATE INDEX bookings_account_idx ON bookings(account_id);
