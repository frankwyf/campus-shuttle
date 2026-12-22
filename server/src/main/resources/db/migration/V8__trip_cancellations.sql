CREATE TABLE trip_cancellations (
    trip_id VARCHAR(36) PRIMARY KEY,
    actor_id VARCHAR(36) NOT NULL,
    reason VARCHAR(300) NOT NULL,
    created_at BIGINT NOT NULL,
    FOREIGN KEY (trip_id) REFERENCES trips(id),
    FOREIGN KEY (actor_id) REFERENCES accounts(id)
);
