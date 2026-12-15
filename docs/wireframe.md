# Authorization workbench wireframe

```text
CardGuard / Authorization workbench          Synthetic session

Account position  ·  Posted / Held / Available
┌───────────────────────┬──────────────────────────┐
│ Compose authorization │ Decision receipt         │
│ Amount and merchant   │ Outcome and reason       │
│ Merchant category     │ Rules in evaluation order│
│ Country and auth ID   │ Contributing signals     │
│ Authorize             │ Clear / Reverse / Refund │
└───────────────────────┴──────────────────────────┘
Account activity  ·  authorization and lifecycle history
```

Present the operator's decision as a readable receipt, with the account position visible above the composer. Keep declines visually distinct using words, iconography, and color. Preserve keyboard order, announced status changes, and a single-column layout on narrow screens. Use synthetic presets to make edge cases easy to demonstrate.
