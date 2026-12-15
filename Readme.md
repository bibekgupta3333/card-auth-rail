# CardGuard

CardGuard is a real-time corporate card authorization simulator with spend controls, atomic holds, idempotent retries, and an auditable transaction lifecycle. The browser workbench uses the same Java 21 and Spring Boot authorization engine as the REST and gRPC APIs.

## Demo

[![Watch the three-minute CardGuard walkthrough on YouTube](docs/media/cardguard-video-preview.jpg)](https://youtu.be/zjwg6Mxf09k)

[Watch the walkthrough on YouTube](https://youtu.be/zjwg6Mxf09k)

![CardGuard workbench showing an approved software purchase, an $85 hold, and the spending rule trace](docs/media/cardguard-workbench.png)

## Try the local demo

From the repository root, start the default in-memory profile with Docker Compose.

```sh
docker compose up --build --wait
curl --fail http://localhost:8080/actuator/health
```

Open the [workbench](http://localhost:8080) and try this sequence with the seeded synthetic card.

1. Run a **Software purchase** and inspect the decision trace. An approval reserves funds without changing the posted balance.
2. Run the request again with the same ID and amount. The original decision returns and the hold stays the same.
3. Select **Clear hold**, then **Ledger entries** to see the balanced journal. You can refund a cleared purchase or reverse an outstanding hold.
4. Select **Blocked category** and run a new authorization. The trace explains why the request was declined.

The default profile resets on restart. With Java 21 and Maven, you can also run `mvn verify` and `mvn spring-boot:run`.

## Architecture

| Component | Responsibility |
| --- | --- |
| Browser workbench, REST, and gRPC | Submit synthetic authorizations and lifecycle operations |
| Spring Boot decision engine | Evaluate card status, spending limits, merchant restrictions, and explainable fraud signals |
| Redis | Commit account state and the audit stream entry together in Lua |
| Kafka | Relay audit events keyed by account ID. The relay advances its cursor after broker acknowledgment. |
| PostgreSQL | Project audit events and check duplicate event IDs for matching payloads |

The default profile uses an in-memory account store and runs without Redis, Kafka, or PostgreSQL. Start the distributed profile to exercise the audit delivery path.

```sh
docker compose -f compose.yaml -f compose.integration.yaml up --build --wait
```

Read the [architecture guide](docs/architecture.md) for the account invariant, audit delivery guarantees, and failure handling. The distributed store rewrites the growing account snapshot on each update, which limits throughput.

## Call the API

This example submits a synthetic $25 authorization. Reuse the same ID and request fields to replay it. A changed payload with the same ID returns a conflict.

```sh
curl --fail-with-body -H 'Content-Type: application/json' \
  -d '{"authorizationId":"auth_demo_one","cardId":"SYN-CARD-001","merchantId":"merchant_demo","merchantCategoryCode":"5734","amountMinor":2500,"currency":"USD","country":"US"}' \
  http://localhost:8080/api/v1/authorizations
```

Run `CARDGUARD_GRPC_ENABLED=true mvn spring-boot:run` to enable the local gRPC server on port 9095. The [protobuf contract](src/main/proto/card_authorization.proto) defines authorization, clearing, reversal, and refund.

## Verified results

The final local k6 runs used an Apple M4 Pro with Docker Desktop. Both profiles were offered 5,000 authorizations per second in separate runs.

| Profile | Run window | Planned / completed | Client p99 | Dropped |
| --- | ---: | ---: | ---: | ---: |
| In memory | 60 s | 300,000 / 300,000 | 5 ms | 0 |
| Distributed | 30 s | 150,000 / 117,657 | 469 ms | 32,343 |

Both profiles passed all 80 reservation race checks. The distributed run produced one PostgreSQL audit row per completed approval after the projection caught up. The distributed target of under 50 ms p99 at 5,000 offered requests per second remains open. See the [benchmark protocol and results](docs/benchmarks.md).

## Observe and verify

```sh
docker compose -f compose.yaml -f compose.integration.yaml -f compose.observability.yaml \
  --profile observability up --build --wait
k6 run load-tests/concurrency.js
k6 run load-tests/authorization.js
```

View [Prometheus](http://localhost:9090) and [Grafana](http://localhost:3000) with the observability profile running. GitHub Actions runs the build and exercises Kafka and PostgreSQL recovery, idempotent replay, and fail-closed behavior after Redis state loss.

CardGuard uses synthetic identifiers and simulated funds. It is a local, PCI-aware portfolio demonstration. The [infrastructure guide](docs/infrastructure.md) covers the Kubernetes and Terraform examples.

[Contributor guide](docs/contributing.md) · [Phase reviews](docs/phase-reviews.md) · [Work breakdown](WBS.md) · [Changelog](CHANGELOG.md)
