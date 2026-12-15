# Project memory

- The account aggregate owns holds, posted balance, and financial decisions. Use integer minor units.
- Synthetic identifiers are the only supported data. The fixture card is `SYN-CARD-001`.
- A duplicate request keeps its original decision. A reused ID with a different business payload is a conflict.
- Put code changes into logical commits using `bibekgupta3333@gmail.com` for both Git identities.
- Record actual verification results. Performance targets and observed metrics belong in separate statements.

## Current handoff

- The default Compose app runs in memory. The distributed overlay enables Redis, Kafka, and PostgreSQL and requires an intact store identity for restart.
- Core scenarios passed a Java 21-targeted offline check with cached supporting libraries. Chromium workbench checks used fixtures. Dependency resolution, container runtime, and measured load verification remain open.
- Phase branches are stacked. Review and merge in phase order once each runtime gate passes. The Git bundle carries the authored branch history because workspace Git metadata could not be written.
- GitHub Actions runs live verification on `dev`. Run **Authorization benchmark** manually for a named store profile, and keep benchmark results tied to the commit and runner recorded in the artifact.
