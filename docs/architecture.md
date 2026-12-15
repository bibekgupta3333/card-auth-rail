# Architecture

CardGuard is a synthetic card authorization simulator. A Java 21 Spring Boot application serves the simulator UI, management REST API, decision engine, and financial lifecycle. Keep domain behavior in account, card, authorization, policy, fraud, lifecycle, and ledger packages as the code grows. The network simulator uses the same public entry points as a browser or k6 client would.

```mermaid
flowchart LR
  Browser[Simulator UI] --> API[Spring Boot API]
  Load[k6 network simulator] --> API
  API --> Decision[Authorization and lifecycle]
  Decision --> Store[Account store]
  Store --> Stream[Redis Stream in durable profile]
  Stream --> Relay[Event relay]
  Relay --> Kafka
  Kafka --> PG[PostgreSQL audit projection]
  API --> Prom[Prometheus]
  Prom --> Grafana
```

Phase 1 supplies the complete local financial path with an in-memory account store. Phase 2 adds the distributed path. Phase 3 collects operational evidence and packages deployment examples. See [WBS](../WBS.md) for acceptance criteria and current status.
