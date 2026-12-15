# Phase reviews

A phase clears review when financial and replay behavior, usability, and verification pass. An independent code review and a successful test run are separate evidence. A blocked runtime gate holds the phase for merge.

## Phase 1 · Local authorization and lifecycle

| Criterion | Verdict | Evidence |
| --- | --- | --- |
| Financial invariants | Pass | An offline Java 21-targeted compilation and execution of six domain test methods verified balances, balanced journals, refunds, fraud, and card and account status. |
| Duplicate requests and concurrency | Pass | The offline run used concurrent requests against the same account and concurrent identical retries. |
| Workbench usability | Pass with fixtures | Chromium exercised authorize, replay, conflict, clear, reverse, refund, freeze, and audit views at desktop and mobile sizes. |
| Spring Boot and Docker | Blocked | Maven Central DNS failed during dependency resolution. The Docker daemon socket was denied. |

**Merge verdict: Hold.**

## Phase 2 · Distributed state and audit

| Criterion | Verdict | Evidence |
| --- | --- | --- |
| Atomic state and outbox | Pass on static review | The Lua commit checks both the expected account snapshot and index owner. Mutations require the Redis store identity and event stream. A cached Jackson snapshot round trip passed. |
| Replay and loss handling | Pass on static review | Broker acknowledgement precedes cursor advancement. PostgreSQL checks duplicate payloads. Missing Redis identity blocks writes and restart. |
| Failure injection | Blocked | Testcontainers and Compose CI cover races, replay, Kafka and PostgreSQL outages, and Redis state loss. Docker and Maven access blocked execution here. |
| gRPC runtime | Blocked | The unary adapter tests require Maven dependency resolution and protobuf generation. |

**Merge verdict: Hold.** Same-identity rollback and partial index damage still require reconciliation.

## Phase 3 · Portfolio operations

| Criterion | Verdict | Evidence |
| --- | --- | --- |
| Configuration and isolation | Pass | Compose configuration, GitHub Actions lint, Kubernetes rendering, Terraform formatting, Grafana JSON, and JavaScript syntax passed. |
| Benchmark design | Pass on review | k6 scripts define a concurrent overspend test and a parameterized latency workload. |
| Runtime observability and performance | Blocked | Docker denied daemon access, Terraform could not fetch providers, and k6 was absent. No performance figures were recorded. |

**Merge verdict: Hold.** The phase branches are `phase/1-authorization`, `phase/2-distributed-audit`, and `phase/3-operations`. Each branch builds on the preceding phase.
