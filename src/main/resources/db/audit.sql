CREATE TABLE IF NOT EXISTS audit_events (
    event_id text PRIMARY KEY,
    account_id text NOT NULL,
    event_type text NOT NULL,
    aggregate_version bigint NOT NULL CHECK (aggregate_version > 0),
    recorded_at timestamptz NOT NULL,
    payload jsonb NOT NULL,
    UNIQUE (account_id, aggregate_version)
);
