# Changelog

## Unreleased

- Define the three-phase delivery plan and document the financial invariants, infrastructure, and workbench.

### Phase 1

- Add synthetic account and card management, configurable rules, and explainable authorization decisions.
- Reserve funds atomically in memory, replay identical requests, and post balanced journals for clearing and refunds.
- Add the decision workbench, Java verification workflow, and Docker demo.

### Phase 2

- Add the gRPC authorization and lifecycle adapter and versioned protobuf contract.
- Add an optional Redis store with atomic Lua commits, a stream-to-Kafka relay, and idempotent PostgreSQL audit projection.
- Require Redis and PostgreSQL store identity agreement at startup and exercise loss and outage scenarios in CI.
- Run the live build and distributed verification workflows on pushes to `dev`.

- Batch Kafka relay sends and PostgreSQL audit writes while preserving at-least-once delivery and replay checks.

### Phase 3

- Verify 5,000 offered authorizations per second for 60 seconds on the default profile with 16 ms p99 and zero drops.
- Reduce Redis reads for a new authorization from four to two before the atomic Lua commit.
- Add Prometheus and Grafana configuration for authorization throughput, latency, and decision outcomes.
- Add Kubernetes, Terraform, and k6 examples and document the performance workload and verification gates.
- Add a manual authorization benchmark workflow with downloadable k6 summaries and runner details.
- Record local k6 screening results for both account stores and verify Kafka, PostgreSQL, and Redis failure handling in CI.
