# System behavior

1. Validate the synthetic request and identify its account.
2. Look up the authorization ID. An identical retry receives the original decision and a changed payload produces a conflict.
3. Evaluate ordered card, policy, balance, velocity, and fraud rules against a consistent account snapshot. Record the evaluated rules and fraud signals with the decision.
4. For an approval, reserve cents and update usage counters in the same atomic write as the authorization and audit event. Store declines without a hold.
5. Clear or reverse a pending hold once. A full clearing posts the debit, a reversal releases the hold, and refunds cannot exceed the cleared amount.
6. Every posted movement creates a balanced pair of ledger entries. Available balance equals posted balance minus active holds.

Use the server clock for UTC budgets and velocity. Keep timestamps descriptive of the caller's event. Use explicit lifecycle operation IDs for safe retries. Treat unknown storage outcomes as retryable with the original ID. See [database design](database.md) for replay semantics.

The simulator uses synthetic IDs and accepts no card numbers, CVVs, or PINs. Keep the playground local. Public hosting requires organization access boundaries, transport security, rate limits, and secret management.
