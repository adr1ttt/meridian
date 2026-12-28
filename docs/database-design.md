# Database design

One PostgreSQL server with a database and a login per service. In production these could be separate
servers without a code change. Flyway creates every table. Money is stored in whole cents.

```mermaid
erDiagram
    users ||--o{ refresh_tokens : has
    categories ||--o{ products : contains
    reservations ||--|{ reservation_lines : holds
    stock ||--o{ reservation_lines : "is held by"
    orders ||--|{ order_lines : contains
    orders ||--|{ order_history : records
    orders ||--o| invoices : "is billed by"
    payments ||--o{ payment_attempts : "is tried by"
```

Lines are drawn only inside a database. Across services there are just ids, such as `payments.order_id`.

## Rules the database keeps

| Rule | How |
|---|---|
| No overselling | `stock_not_oversold`: `CHECK (reserved BETWEEN 0 AND on_hand)` |
| One charge per order | Partial unique index on `payment_attempts (order_id) WHERE status = 'SUCCEEDED'` |
| One running charge per order | Partial unique index on `payment_attempts (order_id) WHERE status = 'PROCESSING'` |
| A repeated checkout finds the first order | `UNIQUE (customer_id, idempotency_key)` on `orders` |
| A message is handled once | Primary key on `inbox (message_id)` |
| One reservation per order | Primary key on `reservations (order_id)` |
| One account per email | Unique index on `lower(email)` |

## Choices worth knowing

- **Order lines copy the name and price.** An old order has to show what was bought, not what the product
  costs today.
- **`order_history` is append-only.** The order page draws its timeline from it.
- **Partial indexes for background jobs.** Expired holds, unanswered commands, unsent emails and unpublished
  outbox rows are indexed only while they are open, so those indexes stay small.
- **Search uses a generated `tsvector` column.** Name counts more than summary, and summary more than
  description. The search box also matches half-typed names.
- **Carts are in Redis.** Each is a hash of product id to quantity. Guest carts expire after 7 days and
  customer carts after 60.

## Outbox and inbox

Services that use Kafka and PostgreSQL share the migration in
[`libs/common`](../libs/common/src/main/resources/db/messaging/V1__outbox_and_inbox.sql). The outbox keeps the
trace id of the request that caused the message, so one trace covers the HTTP call and everything after it.
