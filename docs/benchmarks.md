# Benchmark protocol

Run against an explicitly named store profile with no other workload. Record CPU, memory, Java version, Docker limits, dependency versions, commit, concurrency, account distribution, and whether the run includes retries. Compare both stores only on the same host and configuration.

```sh
k6 run load-tests/concurrency.js
RPS=100 DURATION=30s ACCOUNTS=16 k6 run load-tests/authorization.js
```

Increase the offered rate to 500, 1,000, and 5,000 after the previous run passes. Set `ACCOUNTS` high enough that intentional velocity limits do not dominate. Capture throughput, dropped iterations, p50/p95/p99, HTTP and business outcomes, and CPU and memory. Report steady-state data and repeat each run. Record whether the session used local memory or Redis with audit delivery enabled.

## GitHub Actions

Run **Authorization benchmark** manually on the default branch. Choose `memory` or `redis`, set the offered rate and account count, and keep the same inputs when comparing runs. Each run starts a fresh Compose stack and checks the concurrent-reservation invariant before the 30-second latency workload.

Download the run's `cardguard-benchmark` artifact for the k6 summaries and runner details. GitHub-hosted runners share infrastructure. Use dedicated hardware for the final 5,000 requests-per-second measurement, and include the runner or host details alongside any published results.

The performance gate is p99 under 50 ms at a tested rate of 5,000 authorizations per second, alongside zero duplicate reservations and zero overspend in the race test. No measured latency or throughput results are available from this workspace.
