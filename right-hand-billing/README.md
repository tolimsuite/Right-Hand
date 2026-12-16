# right-hand-billing

Owns price quotes, balance and ledger entries, hold, settlement and refund state, and payment integration. It consumes model pricing configuration and must not own generation task state. Hold, settlement, and refund operations accept an explicit business type and business id; image generation uses `IMAGE_GENERATION` and assistant completion runs use `ASSISTANT_RUN`.
## Billing v2 additions

The module also owns persisted quotes, time-windowed price multipliers (GLOBAL, CAPABILITY, MODEL;
model scope beats capability scope beats global scope, then priority and effective start),
account administration summaries, filtered ledger reads, audited balance adjustments and
failure refunds. All money movement keeps using the existing `FREEZE`, `SETTLE`, `REFUND` and
`ADJUST` ledger rows. Admin adjustment and refund actions carry a reason and operator user id.

New tables: `rh_billing_price_multiplier`, `rh_billing_quote`, `rh_billing_adjustment`,
`rh_billing_refund`. `rh_balance_log` gains nullable `reason` and `operator_user_id` columns.
Billing permissions: `billing:manage`, `billing:adjust`, `billing:refund` (ADMIN) and `billing:quote`
(USER and ADMIN).
