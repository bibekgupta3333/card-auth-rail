# Phase reviews

A phase clears review when financial and replay behavior, usability, and verification pass. An independent code review and a successful test run are separate evidence. A blocked runtime gate holds the phase for merge.

## Phase 1 · Local authorization and lifecycle

| Criterion | Verdict | Evidence |
| --- | --- | --- |
| Financial invariants | Pass | An offline Java 21-targeted compilation and execution of six domain test methods verified balances, balanced journals, refunds, fraud, and card and account status. |
| Duplicate requests and concurrency | Pass | The offline run used concurrent requests against the same account and concurrent identical retries. |
| Workbench usability | Pass with fixtures | Chromium exercised authorize, replay, conflict, clear, reverse, refund, freeze, and audit views at desktop and mobile sizes. |
| Spring Boot and Docker | Pass | Maven verified all ten tests locally. GitHub Actions passed the Java 21 build and Docker smoke workflow. |

**Runtime verification passed.**

## Phase 2 · Distributed state and audit

| Criterion | Verdict | Evidence |
| --- | --- | --- |
| Atomic state and outbox | Pass on static review | The Lua commit checks both the expected account snapshot and index owner. Mutations require the Redis store identity and event stream. A cached Jackson snapshot round trip passed. |
| Replay and loss handling | Pass on static review | Broker acknowledgement precedes cursor advancement. PostgreSQL checks duplicate payloads. Missing Redis identity blocks writes and restart. |
| Failure injection | Pass | The Redis Testcontainers test and the local and hosted Compose workflows verified replay, Kafka and PostgreSQL recovery, and Redis state loss. |
| gRPC adapter | Pass | Maven generated the protobuf classes and the unary adapter test covered authorization, replay, ID conflicts, and clearing. |

**Runtime verification passed.** Same-identity rollback and partial index damage still require reconciliation.

## Phase 3 · Portfolio operations

| Criterion | Verdict | Evidence |
| --- | --- | --- |
| Configuration and isolation | Pass | Compose configuration, GitHub Actions lint, Kubernetes rendering, Terraform formatting, Grafana JSON, and JavaScript syntax passed. |
| Benchmark design | Pass on review | k6 scripts define a concurrent overspend test and a parameterized latency workload. |
| Runtime benchmarks | Measured | Both profiles passed the initial k6 workload and the concurrent reservation checks. See [benchmark results](benchmarks.md#local-screening-results) for each offered rate. |

**Default profile passed the throughput gate.** A 60-second local run at 5,000 offered authorizations per second completed 300,001 requests, with 16 ms p99, zero drops, and all 80 race checks passing. The distributed profile has a separate open verification item.
