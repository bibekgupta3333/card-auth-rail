# ADR 0002 · Commit the decision and audit record together

Status: Accepted

Use a per-account transaction in memory for the baseline. In the distributed profile use Redis Lua to compare and update state and append events in one operation. Relay events to Kafka with acknowledgement after broker confirmation. Consumers tolerate duplicate delivery through a unique PostgreSQL event ID.

Graceful retries cannot recover Redis state lost before persistence or replication. Use AOF for the local profile. Require a PostgreSQL-backed identity to resume a Redis namespace, and reconcile both stores after suspected rollback or partial loss. Stronger production durability is outside this portfolio exercise.
