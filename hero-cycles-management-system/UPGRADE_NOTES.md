# V2 upgrade notes

- Existing Docker volume data is retained when the same Compose project name and volume are reused.
- Previously created draft quotes keep their saved amounts/line snapshots.
- `DatabaseUpgrade.java` adds columns, colour choices, movement ledger, coupon metadata, six additional illustrative models and parts.
- A quote is a **draft**; confirming it is the stock-deduction event. Canceling a confirmed order restores stock; deleting is limited to draft quotes.
- Coupons are **manual**. Demo Welcome Offer becomes `WELCOME5`; Christmas becomes `XMAS10`, and a sample electric-only coupon `ELECTRIC500` is added.
- Color choices are at product-model level, not separate inventory SKUs.
- Backend host port is `8095`, frontend host port `5195`, and MySQL has **no host port mapping**.

Read README.md before upgrading. Do not run `docker compose down -v`.
