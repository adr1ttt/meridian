# Architecture

## Services

| Service | Port | Owns | Talks to |
|---|---|---|---|
| gateway | 8080 | nothing | every service, Redis (rate limits) |
| auth | 8081 | users, refresh tokens, signing key | PostgreSQL |
| product | 8082 | catalogue | PostgreSQL, Redis (cache) |
| cart | 8083 | carts | Redis, Kafka |
| inventory | 8084 | stock, reservations | PostgreSQL, Kafka |
| order | 8085 | orders, invoices, the saga | PostgreSQL, Kafka, product (prices) |
| payment | 8086 | payments, attempts | PostgreSQL, Kafka |
| notification | 8087 | in-app notifications, emails | PostgreSQL, Kafka, SMTP |
| web | 3000 | the storefront | gateway |

Each service has its own database and its own login, so no service can read another one's tables.
`libs/common` holds only what has to match on both sides: the message contracts, the outbox and inbox,
and error handling.

Services are called over HTTP when the customer is waiting for an answer, and through Kafka when the work
has to happen even if somebody is down.

## Placing an order

```mermaid
sequenceDiagram
    actor C as Customer
    participant O as order
    participant I as inventory
    participant P as payment
    participant N as notification

    C->>O: POST /api/orders
    O->>O: read prices from product, save order + ReserveStock
    O-->>C: 202, PENDING
    O->>I: ReserveStock
    I->>O: StockReserved
    O->>P: OpenPayment
    P->>O: PaymentOpened
    Note over O: AWAITING_PAYMENT, 15 minute hold
    C->>P: POST /api/payments/{order}
    P-->>C: 200, SUCCEEDED
    P->>O: PaymentSucceeded
    O->>I: CommitStock
    O->>N: OrderConfirmed
    N-->>C: email and in-app notification
```

The order service runs the saga. It is the only place that knows the sequence, and each step is one
transaction: lock the order, check that it is in the expected state, change it, queue the next command.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> STOCK_RESERVED: stock reserved
    PENDING --> CANCELLED: out of stock
    STOCK_RESERVED --> AWAITING_PAYMENT: payment opened
    AWAITING_PAYMENT --> CONFIRMED: paid
    AWAITING_PAYMENT --> CANCELLED: third decline
    AWAITING_PAYMENT --> CANCELLING: customer cancels or hold runs out
    CANCELLING --> CANCELLED: payment cancelled, stock released
    CANCELLING --> CONFIRMED: the payment got there first
    CONFIRMED --> [*]
    CANCELLED --> [*]
```

`CANCELLING` is there for one race. A customer can press pay in the same second their hold runs out. The
order service does not know which came first, so it asks the payment service, which decides under a row lock.

## Messages

| Topic | Messages | Read by |
|---|---|---|
| `inventory.commands` | ReserveStock, CommitStock, ReleaseStock | inventory |
| `inventory.events` | StockReserved, StockRejected | order |
| `payment.commands` | OpenPayment, CancelPayment | payment |
| `payment.events` | PaymentOpened, PaymentSucceeded, PaymentFailed, PaymentCancelled | order |
| `order.events` | OrderConfirmed, OrderCancelled | notification, cart |

The order id is the partition key, so messages about one order stay in order.

- **Sending.** A message is inserted into the `outbox` table in the same transaction as the change it
  describes. A publisher then moves it to Kafka. A crash in between can send it twice but cannot lose it.
- **Receiving.** The message id goes into the `inbox` table in the same transaction as the work. The
  second copy fails to insert and is skipped.
- **Silence.** If a command has no answer after a minute, the order service sends it again. Receivers answer a
  repeated command the way they answered the first.
- **Failures.** While a database is down, consumers keep trying. Any other error gets five tries, then
  the message moves to `<topic>.dlt`. `scripts/replay-dead-letters.sh <topic>` sends those back after a fix.

## Stock

`ReserveStock` locks the stock rows in id order with `SELECT ... FOR UPDATE`, checks all of them, and then
holds all of them or none. The fixed lock order means two orders with the same products in opposite order
cannot deadlock. Behind that, `CHECK (reserved BETWEEN 0 AND on_hand)` makes PostgreSQL refuse to oversell.

## Payments

`POST /api/payments/{order}` needs an `Idempotency-Key`. The attempt is saved in one transaction, the card
is charged outside of any transaction, and the result is saved in a second one. Two partial unique indexes
allow one successful attempt and one running attempt per order. If the service dies in the middle, a
recovery job repeats the charge with the same attempt id, which the provider treats as the same charge.

## Signing in

The auth service signs 15 minute access tokens with RS256. Services check them with the public key from
`/.well-known/jwks.json`, so they do not call auth for every request. Refresh tokens last 14 days, work once,
and are stored hashed. Using an old one again revokes every token that came from the same sign-in. There is a
10 second grace period for two tabs refreshing together.

The browser never sees a token. The Next.js server keeps both in httpOnly cookies and calls the gateway.

## When things go down

| What | What happens |
|---|---|
| payment | Orders are accepted and hold stock. Paying answers 503 and works again once the service is back. |
| Kafka | Orders wait in the outbox and continue when Kafka returns. |
| PostgreSQL | Requests fail until it is back. Messages already in Kafka are retried until they work. |
| Redis | The catalogue is read from PostgreSQL and rate limits are off. Carts are unavailable. |
| SMTP | Emails are retried with growing pauses. In-app notifications are not affected. |

`scripts/failure-test.sh` runs the first four against the live stack.
