# Hero Cycles Management System — HR Submission

**Full stack:** React + Vite, Spring Boot (Java 21), MySQL 8.4 and Docker Compose.

## Run on your own laptop (Windows / macOS / Linux)

**Prerequisite:** Docker Desktop or Docker Engine with Compose, running before launch.

```bash
git clone https://github.com/gaganngowdaa08/hero-cycles-management-system.git
cd hero-cycles-management-system/hero-cycles-management-system
docker compose up --build -d
```

Open **http://localhost:5195**. For backend API, use **http://localhost:8095/api/health**.

Stop the app with `docker compose down` (keeps data). **Do not use `docker compose down -v` unless you want to permanently delete its MySQL volume.**

**Troubleshooting:** If host ports 5195 or 8095 are occupied, change the left side of the relevant `ports` mapping in `docker-compose.yml`. Docker's first build needs internet access and may take longer than subsequent starts. To inspect problems, run `docker compose ps` and `docker compose logs --tail=100 backend`.

## Application Screenshots

Screenshots from a local demonstration of the application. Displayed records and stock levels may differ on a fresh installation.

### Dashboard

Operations overview, stock alerts and confirmed order statistics.

![Dashboard](screenshots/dashboard.png)

### Cycle Configurator & Dynamic Pricing

Model selection, component quantities, frame colours and itemized pricing.

![Cycle Configurator & Dynamic Pricing](screenshots/configurator.png)

### Quotation Management

Customer quotations and confirmed orders.

![Quotation Management](screenshots/quotations.png)

### Inventory Management

Component stock, godown quantities and reorder levels.

![Inventory Management](screenshots/inventory.png)

### Promotions & Coupons

Fixed and percentage discounts, eligibility and campaign validity.

![Promotions & Coupons](screenshots/promotions.png)

### Product & Component Catalog

Cycle models, bill of materials and reusable components.

![Product & Component Catalog](screenshots/catalog.png)


## Demo scope and safety

This is an illustrative assignment/demo with sample models, sample prices and configurable demo tax assumptions — it is not connected to official Hero Cycles sales systems. On a new machine, Docker initializes a **new local database** from `database/schema.sql`; your current laptop's personal quotation records are not included.

The project deliberately has **no login/role authorization**. Run it on a trusted local computer only. Host ports are bound to `127.0.0.1` by default. Do not expose it on the public internet without authentication and other security hardening. MySQL is internal to Docker and has no published host port. Default MySQL password is for a **local demonstration only**; for your own local password, copy `.env.example` to `.env`, then edit it before the first launch (do not commit `.env`).

The source tree excludes temporary Cloudflare Tunnel and Nginx password-protection files. The latest patch allows a cancelled quotation to be removed from active lists without repeating inventory changes.

---

## How the business workflow works

### 1. Catalog → components → bill of materials

- The demo starts with **8 illustrative cycle models**: two original plus six additional standard/geared/electric variants.
- Catalog → **Add model** allows adding a model, then **Bill of materials** assigns compatible required/optional components and default quantities.
- Catalog → **Add part** adds a reusable component. A new part requires a price-book entry and received stock before it can be included in a quote.
- Catalog also allows soft-archiving models/components, and adding/editing/removing frame-colour choices. Historical quotation snapshots are preserved.
- **Colour is a selectable configuration attribute**; this demo does not separately track per-colour finished-cycle inventory. Inventory tracks physical *components* by godown.

### 2. Inventory: receive, adjust and audit

- Go to **Inventory → Receive stock**. Choose component + godown, positive quantity, and enter a reason. Example: `+50` brake pads delivered to `Bengaluru Central`.
- To record loss, damage, recount or outbound corrections, use the adjust control and a *negative* quantity, e.g. `-2`. Quantity cannot go below zero.
- You can change the reorder threshold per stock row. New godown+component combinations are created automatically when stock is received.
- The **Movements** tab shows each adjustment, deduction and cancellation with its timestamp and reason.
- Stock is *not* consumed when calculating or saving a quotation.

### 3. Configurator / quotation

- Select cycle model and frame colour, then choose the number of cycles and component quantities *per cycle*.
- Example: one cycle with **5 brake pads** requires five pads; if stock is 25 and the quotation is later confirmed, it drops to 20. Two such cycles consume 10.
- **Preview price** calculates subtotal, coupon, discount, sample tax and payable amount without saving anything.
- **Save quotation** stores a snapshot including each component's effective price, line discounts and total. Required parts cannot be omitted.
- **Quotations** allows view details, edit/recalculate drafts, delete drafts, confirm an order, and cancel a confirmed order. Confirming uses database transactions and row locks to deduct stock from godowns. Canceling restores precisely the quantities deducted. Confirmed orders cannot be silently edited or deleted.
- Existing older saved quotations remain present and unchanged.

### 4. Promotions / coupon eligibility

- Manage coupon code, name, percent/fixed discount, validity dates, category restriction, minimum order and maximum discount in **Promotions**.
- Coupon codes must be **entered in the Configurator**; no discount is silently forced onto every quote.
- Seeded demonstration codes (validity dates still apply): `WELCOME5`, `XMAS10`, `ELECTRIC500`.
- Invalid, inactive, out-of-date, under-minimum and category-incompatible coupons result in a visible validation error; a matching code shows its exact savings in the breakdown.
- Inactive campaigns are retained for history rather than physically deleted.

### 5. Effective-dated price book

- Inventory → **Price book → Schedule a price** chooses component, new price, effective start date. Dates must progress forward, preventing overlapping ranges. Existing open-ended prices close the preceding day.
- New quotations use the price in force *today*, while older quotes keep their saved historical prices.

## REST endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/health` | Health check |
| GET / POST | `/api/products` | Active models / create |
| PUT / DELETE | `/api/products/{id}` | Edit / archive model |
| GET / PUT | `/api/products/{id}/components` | Read / replace model bill of materials |
| GET / POST | `/api/products/{id}/colors` | List / add frame colours |
| PUT / DELETE | `/api/colors/{id}` | Edit / delete colour |
| GET / POST | `/api/components` | List / add components |
| PUT / DELETE | `/api/components/{id}` | Edit / archive component |
| GET | `/api/inventory` | Inventory by godown |
| POST | `/api/inventory/adjust` | Receive / adjust stock |
| PUT | `/api/inventory/{id}/reorder` | Reorder threshold |
| GET | `/api/inventory/movements` | Stock audit history |
| GET / POST | `/api/prices` | Price history / schedule effective price |
| GET / POST | `/api/promotions` | List / create coupons |
| PUT / DELETE | `/api/promotions/{id}` | Edit / deactivate coupon |
| POST | `/api/pricing/preview` | Calculate without saving |
| POST | `/api/pricing/calculate` | Save draft quotation |
| GET | `/api/quotations` | List quotations |
| GET / PUT / DELETE | `/api/quotations/{id}` | Detail / edit draft / delete draft |
| POST | `/api/quotations/{id}/confirm` | Confirm and deduct inventory |
| POST | `/api/quotations/{id}/cancel` | Cancel / restore confirmed stock |

### Example pricing request

```json
{
  "customerName": "Gagan",
  "productId": 1,
  "cycleQuantity": 1,
  "color": "Hero Red",
  "couponCode": "WELCOME5",
  "items": [
    {"componentId":1,"quantity":1},
    {"componentId":2,"quantity":1},
    {"componentId":3,"quantity":2},
    {"componentId":4,"quantity":1},
    {"componentId":5,"quantity":1},
    {"componentId":14,"quantity":5}
  ]
}
```

Preview endpoint returns the same breakdown but doesn't store it. Saving the quotation does **not** reduce inventory; `/confirm` does.

### Example stock receipt

```json
{"componentId":14,"godown":"Bengaluru Central","change":25,"reason":"Supplier delivery"}
```

## Architecture & data integrity

`React → Spring Boot REST / JDBC → MySQL`. Database upgrades execute on backend startup. `@Transactional` is used to atomically confirm/cancel inventory changes, maintain quote items, and update effective price history. MySQL stock records are locked with `SELECT ... FOR UPDATE`; negative inventory is rejected.

**Demo limitations:** There are no users, login, roles, purchase orders, supplier accounts, product photo uploads, export PDF, colour-specific finished-goods stock, returns/exchanges, tax-law configuration, and no production-grade deployment hardening. Authentication, audit for *all* catalog changes, inventory reservations, idempotency keys for real payment/order integrations and comprehensive automated integration tests are recommended before any real business deployment.

## What has actually been validated

Java sources were checked with `javac` using minimal local Spring/validation API stubs, and React JSX was parsed with TypeScript's JSX parser. **An actual Maven/Docker integration build and real database E2E smoke test have not been run in the authoring environment.** Run `docker compose up --build` and verify the important workflows before submitting.
