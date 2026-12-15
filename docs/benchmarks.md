# Benchmark protocol

Run against an explicitly named store profile with no other workload. Record CPU, memory, Java version, Docker limits, dependency versions, commit, concurrency, account distribution, and whether the run includes retries. Compare both stores only on the same host and configuration.

```sh
k6 run load-tests/concurrency.js
RPS=100 DURATION=30s ACCOUNTS=16 k6 run load-tests/authorization.js
RPS=5000 DURATION=60s WARMUP=10s ACCOUNTS=1000 VUS=750 \
  k6 run --summary-export authorization.json load-tests/authorization.js
```

Increase the offered rate to 500, 1,000, and 5,000 after the previous run passes. Reuse the same `ACCOUNTS` (up to 5,000), fixture policy, `DURATION`, `WARMUP`, `WARMUP_RPS` and `VUS` when comparing changes. Account count controls how quickly each account's history grows. Very concentrated traffic can hit the simulator's per-card velocity cap of 100,000 requests per minute. The runner provisions fixtures in bounded batches, warms the application at up to 250 requests/s by default, then drains warm-up requests before starting measurement on those same accounts. Set `WARMUP=0s` for cold-start experiments.

Use the measured `iterations{scenario:authorization}` count and `dropped_iterations{scenario:authorization}` for rate accounting. Divide completions by the configured measured seconds. Completions include in-flight requests that finish during the drain period. k6's displayed iteration rate includes time outside the measured window. Report the client p50/p95/p99, the more precise tagged HTTP timings, HTTP and business outcomes, and CPU and memory. The client timer measures elapsed whole milliseconds including connection acquisition. The tagged HTTP timer starts after obtaining a connection.

Set `VUS` to hold the pool fixed between runs. The default preallocates enough VUs for 150 ms of concurrent work at the offered rate, or three times the configured p99 limit when greater. Drops can reflect generator limits or slower responses holding VUs. Check generator CPU, compare an adequately provisioned VU pool, and retain failed thresholds in reports. Use fresh stacks, repeat each run, and record whether Redis audit delivery was enabled. [Grafana k6 arrival-rate VU allocation](https://grafana.com/docs/k6/latest/using-k6/scenarios/concepts/arrival-rate-vu-allocation/)

## GitHub Actions

Run **Authorization benchmark** manually on the default branch. Choose `memory` or `redis` and configure rate, account count, durations, and preallocated VUs. Each run starts a fresh Compose stack and checks the concurrent-reservation invariant before the latency workload.

Download the run's `cardguard-benchmark` artifact for the k6 summaries, workload configuration, measured-window counts, generator resource use, and runner details. GitHub-hosted runners share infrastructure. Use dedicated hardware for the final 5,000 requests-per-second measurement, and include the runner or host details alongside any published results.

The performance gate requires at least the planned number of completions, zero dropped iterations, p99 under 50 ms at 5,000 offered authorizations per second, and zero duplicate reservations and overspend in the race test.


## Local screening results

Measured on December 14, 2026 with application code from `b5dfd04`. The Apple M4 Pro host had 12 CPU cores and 24 GiB RAM. Docker Desktop 28.5.1 allocated 12 virtual CPUs and approximately 7.7 GiB RAM. The app ran in its Java 21 container and k6 1.0.0 ran on the host.

Each row is a single 30-second run on a fresh Compose stack. The 100 RPS runs used 16 synthetic accounts. Higher rates used 256. The client measured elapsed request time in whole milliseconds. Completed authorizations per second come from k6's iteration rate, which includes time spent finishing in-flight work.

| Store | Offered req/s | Completed req/s | p50 ms | p95 ms | p99 ms | Dropped |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| memory | 100 | 99.8 | 1 | 3 | 4 | 0 |
| memory | 500 | 488.1 | 1 | 1 | 3 | 0 |
| memory | 1,000 | 976.1 | 1 | 1 | 2 | 0 |
| memory | 5,000 | 4,866.8 | 1 | 4 | 20 | 535 |
| redis | 100 | 99.7 | 5 | 7 | 8 | 0 |
| redis | 500 | 479.3 | 2 | 4 | 8 | 0 |
| redis | 1,000 | 919.4 | 6 | 117 | 157 | 1,051 |


Both profiles passed 20 concurrent reservation races with zero failed checks. Across the latency runs, every completed authorization had the expected decision and no authorization returned an HTTP error.

The memory profile measured 20 ms p99 at 5,000 offered requests per second and dropped 535 iterations. Redis reached 157 ms p99 and dropped 1,051 iterations at 1,000 offered requests per second, so higher Redis rates were skipped. The runs leave the combined throughput and latency gate open. The HTTP measurements exclude Kafka-to-PostgreSQL projection lag.

## Redis read optimization

On the same host, each run used a fresh distributed stack, 20 reservation races, then 30 seconds at 1,000 offered requests/s with 256 accounts and 100 virtual users. The baseline ran on the health-check branch at `dfe8026`, whose tree matches `e731f50`. Both follow-ups used the same image built from `23ff2c4`.

| Run | Completed req/s | p50 ms | p95 ms | p99 ms | Dropped |
| --- | ---: | ---: | ---: | ---: | ---: |
| Baseline | 930.5 | 6 | 113 | 132 | 778 |
| Two reads, first run | 955.3 | 3 | 52 | 113 | 170 |
| Two reads, repeat | 947.5 | 4 | 96 | 112 | 242 |

All three runs passed 80 race checks each and recorded zero HTTP failures and unexpected decisions. Redis command statistics confirmed two HMGET calls for a new uncontended authorization. The atomic commit still compares the full account snapshot.

Both follow-ups missed the p99 and zero-drop thresholds. The fixed virtual-user pool filled, and the measurements include startup effects and growing account history. These short runs cannot isolate the remaining bottleneck. Repeat with a larger pool and monitor client CPU and snapshot sizes before increasing the offered rate.

## Default profile at 5,000 requests per second

On the same Apple M4 Pro and Docker Desktop configuration, each run used a fresh Java 21 app container, a separate 15-second warm-up at 500 requests per second, and 20 reservation races. The measured workload used 1,000 synthetic accounts, 650 preallocated virtual users, and an offered rate of 5,000 requests per second.

| App revision | Measurement | Completed authorizations | p50 ms | p95 ms | p99 ms | Dropped |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `23ff2c4` | 30 s | 150,001 | 1 | 3 | 13 | 0 |
| `a2c4d9f` | 60 s | 300,001 | 1 | 4 | 16 | 0 |

Both runs passed all 80 reservation race checks, with zero HTTP failures and zero unexpected authorization decisions. The 60-second run recorded a native k6 HTTP p99 of 15.46 ms. k6 schedules arrivals at the configured rate and waits for in-flight work to finish. Its iteration-rate summary includes that drain period and reported 4,901.4 completed iterations per second on the 60-second run. The completion count and zero dropped iterations confirm that all scheduled arrivals were served.
