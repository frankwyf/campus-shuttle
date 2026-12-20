CREATE TABLE routes (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  origin_id VARCHAR(36) NOT NULL,
  destination_id VARCHAR(36) NOT NULL,
  FOREIGN KEY (origin_id) REFERENCES stops(id),
  FOREIGN KEY (destination_id) REFERENCES stops(id)
);
CREATE TABLE vehicles (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(80) NOT NULL UNIQUE,
  capacity INT NOT NULL CHECK (capacity > 0 AND capacity <= 100)
);
CREATE TABLE service_calendars (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  zone_id VARCHAR(80) NOT NULL,
  start_date VARCHAR(10) NOT NULL,
  end_date VARCHAR(10) NOT NULL,
  weekday_mask INT NOT NULL
);
CREATE TABLE service_exceptions (
  calendar_id VARCHAR(36) NOT NULL,
  service_date VARCHAR(10) NOT NULL,
  enabled INT NOT NULL,
  PRIMARY KEY (calendar_id, service_date),
  FOREIGN KEY (calendar_id) REFERENCES service_calendars(id)
);
CREATE TABLE trip_templates (
  id VARCHAR(36) PRIMARY KEY,
  route_id VARCHAR(36) NOT NULL,
  vehicle_id VARCHAR(36) NOT NULL,
  calendar_id VARCHAR(36) NOT NULL,
  local_departure VARCHAR(5) NOT NULL,
  duration_seconds INT NOT NULL,
  FOREIGN KEY (route_id) REFERENCES routes(id),
  FOREIGN KEY (vehicle_id) REFERENCES vehicles(id),
  FOREIGN KEY (calendar_id) REFERENCES service_calendars(id)
);
ALTER TABLE trips ADD COLUMN template_id VARCHAR(36);
ALTER TABLE trips ADD CONSTRAINT trips_template_fk FOREIGN KEY (template_id) REFERENCES trip_templates(id);
ALTER TABLE trips ADD COLUMN service_date VARCHAR(10);
CREATE UNIQUE INDEX trips_template_date_idx ON trips(template_id, service_date);
