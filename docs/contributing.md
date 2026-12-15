# Engineering and agent requirements

- Java 21, Spring Boot 3.5, Maven, JUnit 5, and the standard Spring directory layout.
- Keep four-space Java indentation. Prefer objects for domain state and rules and use functional transformations where they make code easier to read. Represent money in cents.
- Give parallel agents disjoint file ownership. Agree on input and output contracts first. Use the codebase graph for discovery when indexed.
- Keep one PR per phase and retain logical commits. Use `bibekgupta3333@gmail.com` for commit author and committer.
- Review each phase independently. Judge financial correctness, replay/concurrency, usefulness, and verification on a pass/fail basis. Block a merge on any failed gate. Record evidence and limitations in the phase review.
- Update [WBS](../WBS.md), [changelog](../CHANGELOG.md), and [project memory](../MEMORY.md) with verified outcomes.
