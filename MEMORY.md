# Project memory

- The account aggregate owns holds, posted balance, and financial decisions. Use integer minor units.
- Synthetic identifiers are the only supported data. The fixture card is `SYN-CARD-001`.
- A duplicate request keeps its original decision. A reused ID with a different business payload is a conflict.
- Put code changes into logical commits using `bibekgupta3333@gmail.com` for both Git identities.
- Record actual verification results. Performance targets and observed metrics belong in separate statements.

## Current handoff

- The default Compose app runs in memory. The distributed overlay enables Redis, Kafka, and PostgreSQL and requires an intact store identity for restart.
- Maven verification, the Docker smoke check, and distributed failure-injection checks passed. Chromium workbench checks used API fixtures.
- `dev` is the GitHub default branch. PRs #1 and #2 added runtime verification and the local health check.
- Redis card ownership is fixed at creation. Authorization resolves that index, then reads the snapshot and authorization owner together. Revisit this lookup if cards ever move between accounts.
- GitHub Actions runs live verification on `dev`. Run **Authorization benchmark** manually for a named store profile, and keep benchmark results tied to the commit and runner recorded in the artifact.
- The default profile passed the 5,000 requests-per-second run for 60 seconds. Track the distributed profile separately and keep replay and outage checks enabled.
- The distributed capacity test fell short at 5,000 requests per second. Audit batching preserved replay, and Redis still rewrites a growing account snapshot on every update.
