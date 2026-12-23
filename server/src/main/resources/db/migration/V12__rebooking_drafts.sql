CREATE TABLE rebooking_drafts (
  id VARCHAR(36) PRIMARY KEY,
  account_id VARCHAR(36) NOT NULL,
  original_booking_id VARCHAR(36) NOT NULL,
  created_at BIGINT NOT NULL,
  closed BOOLEAN NOT NULL DEFAULT FALSE,
  FOREIGN KEY (account_id) REFERENCES accounts(id),
  FOREIGN KEY (original_booking_id) REFERENCES bookings(id)
);
CREATE INDEX rebooking_drafts_account_idx ON rebooking_drafts(account_id, closed);
CREATE TABLE rebooking_legs (
  draft_id VARCHAR(36) NOT NULL,
  leg_position INT NOT NULL,
  trip_id VARCHAR(36) NOT NULL,
  request_key VARCHAR(36) NOT NULL UNIQUE,
  booking_id VARCHAR(36),
  PRIMARY KEY (draft_id, leg_position),
  FOREIGN KEY (draft_id) REFERENCES rebooking_drafts(id),
  FOREIGN KEY (trip_id) REFERENCES trips(id),
  FOREIGN KEY (booking_id) REFERENCES bookings(id)
);
