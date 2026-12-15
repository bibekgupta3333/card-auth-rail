# Database design

The account aggregate is the consistency boundary for balances, active holds, card policy, usage, authorizations, and the lifecycle. Money uses integer minor units. Each journal movement has equal total debits and credits.

The distributed profile stores an encoded account snapshot with its version in Redis. Lua compares the expected version and atomically saves the snapshot, authorization lookup, and new audit records to a stream. Retries reread the snapshot and reevaluate against current state. A shared `{ledger}` hash tag keeps the demonstration keys in one Redis Cluster slot. Account-level sharding would require an account-scoped request key or a different registry design.

PostgreSQL is an audit projection. The audit table uses an event ID primary key for deduplication, plus a unique account ID and aggregate version. A duplicate must match the stored JSON payload. The audit insert itself is the durable deduplication record. A relational ledger projection and operator reconciliation can be built from events only once their schema captures all journal postings and replay has been verified. The application serves the active account ledger from its account store.

## Recovery boundaries

On startup PostgreSQL supplies the Redis store identity. A new identity can initialize an empty Redis namespace. Later startups must see the same identity and event stream. Lua also checks the identity and stream before each write. A creation marker guards against recreating a missing account snapshot when its remaining state survives.

After suspected inconsistent backups, partial index loss, or AOF rollback, stop the Redis profile and restore both stores from compatible backups or reconcile against the audit trail. The identity guard detects full namespace loss and some partial loss. Same-identity history rollback requires reconciliation. A failure during first-time bootstrap can leave an orphan Redis namespace and also requires operator review.

The Redis stream is untrimmed in this demo. For a PostgreSQL outage beyond Kafka retention, stop the app, remove the Redis relay cursor, and restart from retained stream history after reconciling the stores. This replays the entire stream. The PostgreSQL projection verifies duplicate payloads and refuses conflicting history.
