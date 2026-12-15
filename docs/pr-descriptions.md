# CardGuard pull request bodies

These are the editable local PR records. The three phase branches were merged into local `main` in order with merge commits. The Git notes under `refs/notes/cardguard-prs` contain the same bodies. Hosted verification remains pending.

## PR 1 · Build the authorization workbench

Branch `phase/1-authorization` · Proposed GitHub base `dev` · Local merge into `main` as `888f074`

### Summary

- Add a Java 21 Spring Boot simulator with spend rules, explainable fraud scoring, and synthetic card controls.
- Reserve cents atomically, replay identical authorization requests, and reject a reused ID with a changed request.
- Support clearing, reversal, and refunds with balanced ledger entries. Show decisions, rule traces, balances, and activity in the workbench.

### Verification

Six domain tests passed in a Java 21-targeted offline run, including overspend and duplicate request races. Chromium passed desktop and mobile workbench flows against API fixtures. Live Spring Boot and Docker checks are pending.

### Review focus

Check that available balance equals posted balance minus active holds and that retries cannot reserve or debit funds twice.

## PR 2 · Persist decisions and replay audit events

Branch `phase/2-distributed-audit` · Target `main` · Local merge `f914afb`

### Summary

- Expose authorization and lifecycle operations through gRPC.
- Commit the Redis account snapshot and outbox event in a single Lua operation.
- Acknowledge the relay cursor after Kafka confirms delivery. Deduplicate in PostgreSQL and reject conflicting replay payloads.
- Require the stored identity before writing or restarting the Redis profile after namespace loss.

### Verification

Static review and the Jackson snapshot round trip passed. Live gRPC, Testcontainers, and Compose verification are pending. The distributed workflow covers Kafka and PostgreSQL outages, Redis loss, and replay.

### Review focus

Check that Kafka failures leave events available for replay and that the projection stores each event once. Same-identity rollback still requires reconciliation.

## PR 3 · Add operations dashboards and load checks

Branch `phase/3-operations` · Target `main` · Local merge `458e950`

### Summary

- Add Prometheus and Grafana views for request rate, latency, and decision outcomes.
- Add Kubernetes and Terraform examples for a demo cluster and k6 workloads for latency and concurrent overspend.
- Document benchmark conditions and reporting so runs can be compared.

### Verification

Compose configuration, workflow lint, Kubernetes rendering, Terraform formatting, Grafana JSON parsing, and JavaScript syntax passed. Live dashboards and k6 runs are pending. The 50 ms p99 at 5,000 authorizations per second remains a target.

### Review focus

Check dashboard queries against live metrics and verify that the concurrency workload enforces the available-balance invariant.
