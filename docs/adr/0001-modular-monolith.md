# ADR 0001 · Start with a modular monolith

Status: Accepted

Use Spring Boot and Maven with the conventional `src/main/java`, `src/main/resources`, and `src/test/java` layout. Separate the domain and storage ports from HTTP and external integrations. REST serves the playground, with the Phase 2 gRPC contract defining a machine-facing adapter.

This supports one understandable financial critical section and low local setup cost. Use object-oriented domain behavior and interfaces by default, with records and small pure functions for values and transformations. The 90/10 split is a design preference.
