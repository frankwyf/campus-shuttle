ALTER TABLE accounts ADD COLUMN enabled BOOLEAN NOT NULL DEFAULT TRUE;
CREATE INDEX sessions_account_idx ON sessions(account_id);
