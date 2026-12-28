# Meridian

An online shop built as eight Spring Boot services and a Next.js storefront. The shop is small. The point is
what happens underneath: orders that finish even when services crash, cards that are charged once, and stock
that cannot be sold twice.

![The storefront](docs/screenshots/home.jpg)

## What it solves

| Problem | Answer |
|---|---|
| A hundred people want the last unit | Row locks in a fixed order, and a database constraint behind them |
| Someone presses pay five times | Idempotency keys, and a unique index that allows one successful charge |
| A service dies halfway through an order | A saga with an outbox and an inbox: messages may repeat but never get lost |
| The hold runs out while a payment is going through | The payment service decides who was first |
| Everyone looks at the same products | Redis cache in front of the catalogue, cleared when a product changes |

## Architecture

```mermaid
flowchart LR
    B([Browser]) --> W[web<br/>Next.js]
    W --> G[gateway]
    G --> A[auth]
    G --> P[product]
    G --> C[cart]
    G --> I[inventory]
    G --> O[order]
    G --> Y[payment]
    G --> N[notification]
    O -- prices --> P
    O <--> K{{Kafka}}
    I <--> K
    Y <--> K
    K --> N
    K --> C
    N --> M([Email])
```

Every service that stores data has its own PostgreSQL database. Carts, the product cache and rate limits are
in Redis. [docs/architecture.md](docs/architecture.md) walks through an order step by step.

**Backend** Java 21, Spring Boot 4, Spring Cloud Gateway, Kafka, PostgreSQL 17, Redis 7, Flyway, Resilience4j
**Frontend** Next.js 16, React 19, TypeScript, Tailwind CSS 4
**Monitoring** Prometheus, Grafana, Loki, Zipkin
**Testing** JUnit, Testcontainers, k6, GitHub Actions

## Run it

You need [Docker Desktop](https://www.docker.com/products/docker-desktop/) with about 6 GB of memory. Java
and Node come with the images.

```bash
git clone https://github.com/adr1ttt/meridian.git
cd meridian
cp .env.example .env
docker compose up -d --build --wait
```

The first build downloads a lot and takes several minutes. Then open:

| | |
|---|---|
| Shop | http://localhost:3000 |
| Order emails | http://localhost:8025 |
| API | http://localhost:8080 |

| Demo login | Password | |
|---|---|---|
| `customer@meridian.test` | `meridian-demo` | |
| `admin@meridian.test` | `meridian-demo` | sees the Admin page |

At checkout, Visa 4242 works and Visa 0002 is declined. No real payments are made.

`docker compose down` stops everything. Add `-v` to delete the data too.

### Dashboards

```bash
TRACING_ENABLED=true docker compose --profile monitoring up -d --wait
```

In PowerShell, set `TRACING_ENABLED=true` in `.env` and leave it out of the command.
Grafana is at http://localhost:3001 (`admin` / `meridian`), Zipkin at http://localhost:9411 and Prometheus at
http://localhost:9090.

![Grafana during the load tests](docs/screenshots/grafana.png)

## Screenshots

| Product | Order |
|---|---|
| ![Product page](docs/screenshots/product.jpg) | ![Confirmed order](docs/screenshots/order.jpg) |

| Checkout | Admin |
|---|---|
| ![Checkout](docs/screenshots/checkout.jpg) | ![Admin orders](docs/screenshots/admin.jpg) |

The product pictures are 3D renders made for this project.

## Results

| | |
|---|---|
| 100 people buy the last unit at once | 1 order, 99 told it is sold out |
| 40 shoppers ordering for 30 seconds, each payment sent 5 times | 797 orders, 797 charges |
| Order placed to order confirmed, in that run | 1.50 s median, 1.95 s at the 95th percentile, 0.6 s of it the simulated bank |
| 1,000 people browsing | 791 requests per second, no failures, 20 ms at the 95th percentile |

Everything ran on one 4-core machine, including the load generator. The full numbers and how to repeat them are
in [docs/benchmarks.md](docs/benchmarks.md).

## Tests

```bash
./mvnw verify                 # needs Docker, starts real PostgreSQL, Redis and Kafka
scripts/smoke-test.sh         # orders, declines, cancellations and a race for the last unit
scripts/failure-test.sh       # stops payment, Kafka, PostgreSQL and Redis in the middle of orders
```

The scripts run against the live stack and need `jq`. On Windows, use Git Bash or WSL. CI runs all three on
every push.

## What was hard

- **Paid or cancelled.** A hold can run out while the card is being charged. The order service cannot tell which
  came first, so the order waits in `CANCELLING` until the payment service answers.
- **Outages that look like bad messages.** Consumers gave up on a message after five tries. That is right for a
  broken message and wrong when the database is down for a minute, because a successful payment could end
  up parked. Now outages are waited out.
- **Virtual threads and Kafka.** With Kafka stopped, the order service stopped answering altogether, but only on
  machines with few cores. The Kafka client held on to every carrier thread that Java 21's virtual threads run
  on. The outage test caught it in CI, and the services now use ordinary threads.
- **A hidden limit.** Under load the gateway answered 503 while every service was idle. Spring Cloud's circuit
  breaker comes with a bulkhead that allows 25 calls at once. The load test found it.

More of the reasoning is in [docs/technical-decisions.md](docs/technical-decisions.md).

## Limits

- Payments are simulated. The provider sits behind the `CardProvider` interface, but there is no real one.
- There is one Kafka broker and one PostgreSQL server, so this survives crashes but not a lost disk.
- The key that signs tokens is stored in the auth database. A real deployment would use a key vault.
- The gateway trusts `X-Forwarded-For` from the web server. Do not expose port 8080 to the internet as it is.
- There are no refunds, password resets or email confirmation.

## Next

Refunds as a second saga, Kubernetes manifests, and a real payment provider in test mode.

## Docs

[Architecture](docs/architecture.md) · [Database design](docs/database-design.md) ·
[API reference](docs/api-reference.md) · [Benchmarks](docs/benchmarks.md) ·
[Technical decisions](docs/technical-decisions.md)

[MIT licence](LICENSE)
