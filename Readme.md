# CardGuard

CardGuard is a portfolio simulator for corporate card authorization and spend control. The browser workbench sends synthetic transactions to the same engine used by REST and gRPC. It shows the balance, the decision with its rule trace, and the ledger and audit activity that follow.

## Run the workbench

```sh
docker compose up --build --wait
```

Check that the app is ready with `curl --fail http://localhost:8080/actuator/health`.

Open http://localhost:8080. Submit an authorization for the seeded card, replay its request ID, then clear or reverse its hold. Clear an approved authorization before refunding it. The workbench accepts synthetic card and merchant identifiers.

With Java 21 and Maven, run `mvn verify` and then `mvn spring-boot:run`. The default store is in memory and resets on restart.

## Run the distributed demo

```sh
docker compose -f compose.yaml -f compose.integration.yaml up --build --wait
```

Redis commits the account snapshot and event stream entry in one Lua operation. The relay publishes to Kafka by account ID and advances its cursor after broker acknowledgement. PostgreSQL verifies duplicates by event ID and stores the audit history. The app serves current balances and the ledger from the account store. The snapshot approach trades throughput and long-running state growth for a small, inspectable demo.

For a local gRPC server, run `CARDGUARD_GRPC_ENABLED=true mvn spring-boot:run`. It binds to loopback port 9095. The [protobuf file](src/main/proto/card_authorization.proto) defines the four operations. To inspect a simulated authorization over REST:

```sh
curl --fail-with-body -H 'Content-Type: application/json' \
  -d '{"authorizationId":"auth_demo_one","cardId":"SYN-CARD-001","merchantId":"merchant_demo","merchantCategoryCode":"5734","amountMinor":2500,"currency":"USD","country":"US"}' \
  http://localhost:8080/api/v1/authorizations
```

## Observe and verify

```sh
docker compose -f compose.yaml -f compose.integration.yaml -f compose.observability.yaml \
  --profile observability up --build --wait
k6 run load-tests/concurrency.js
k6 run load-tests/authorization.js
```

Prometheus is on port 9090 and Grafana on port 3000. See the [infrastructure guide](docs/infrastructure.md), [benchmark protocol](docs/benchmarks.md), and [phase reviews](docs/phase-reviews.md) for evidence and limitations. The 50 ms p99 at 5,000 authorizations per second is a target. CardGuard is a local, PCI-aware demonstration.

[Architecture](docs/architecture.md) · [Work breakdown](WBS.md) · [Changelog](CHANGELOG.md) · [Contributor guide](docs/contributing.md)
