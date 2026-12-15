# Work breakdown structure

## Phase 1 · Local authorization and lifecycle

- [x] Standard Spring Boot build, demo data, and Docker app
- [x] REST authorization, spend controls, fraud explanation, and idempotency
- [x] Clearing, reversal, refunds, ledger, and concurrency tests
- [x] Browser workbench with lifecycle controls

Live Spring Boot, Docker smoke, and hosted CI checks passed.

## Phase 2 · Distributed state and audit trail

- [x] Redis atomic commit and stream, Kafka relay, and PostgreSQL event deduplication
- [x] Versioned protobuf contract and gRPC adapter
- [x] Run build and distributed verification on pushes to `dev`
- [x] Run the distributed replay and failure-injection workflow

## Phase 3 · Portfolio operations

- [x] Compose monitoring profile, Grafana, and Prometheus
- [x] Kubernetes, Terraform, CI, and k6 workload examples
- [x] Record phase reviews and benchmark protocol
- [x] Add a manual k6 workflow that saves run evidence
- [x] Run k6 and record benchmark results
- [x] Remove the redundant Redis account read during authorization
- [x] Sustain 5,000 offered authorizations per second under the latency and correctness thresholds on the default profile
- [ ] Verify the same workload with Redis and Kafka-to-PostgreSQL audit delivery enabled
