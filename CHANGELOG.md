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

### Phase 3

- Add Prometheus and Grafana configuration for authorization throughput, latency, and decision outcomes.
- Add Kubernetes, Terraform, and k6 examples and document the performance workload and verification gates.
