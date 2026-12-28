# Benchmarks

Measured on one 4-core machine with 16 GB of memory. The services, databases, Kafka and k6 all shared it, so
these numbers show how the system behaves, not how far it could scale.

## The last unit

100 customers order the same product at the same moment, and one unit is left.

| Orders that got it | Told it is sold out | Oversold |
|---|---|---|
| 1 | 99 | 0 |

## Checkout

40 shoppers place and pay for orders for 30 seconds. Every payment request is sent five times with the same key.

| | |
|---|---|
| Orders confirmed | 845 |
| Charges | 845 |
| Order to confirmation, median | 1.45 s |
| Order to confirmation, 95th percentile | 1.72 s |

The simulated card provider takes 600 ms of that. Monitoring and tracing were on. This was the second run. Right after a restart, while Java is
still warming up, the same test confirmed 549 orders with a 95th percentile of 5.2 s, also with one charge each.

## Browsing, with and without the cache

1,000 virtual users open a category and then a product, with a second between clicks. Each setup was warmed up
with one full run before measuring.

| | Requests per second | Median | 95th percentile | Failures |
|---|---|---|---|---|
| With Redis cache | 787 | 3.2 ms | 35.7 ms | 0 |
| Without | 788 | 3.0 ms | 23.6 ms | 0 |

The cache does not make pages faster here. With 20 products everything PostgreSQL needs is in memory already, and
asking Redis costs about the same. What the cache does is take the work away from the database:

| 200 catalogue reads | Table and index scans in PostgreSQL |
|---|---|
| With Redis cache | 0 |
| Without | 300 |

An early comparison without a warm-up run showed the cache as five times faster. That was Java warming up, not
the cache.

## Repeat it

```bash
docker compose -f docker-compose.yml -f docker-compose.loadtest.yml up -d --wait
k6() { docker run --rm --network host -v "$PWD/load-tests:/t:ro" grafana/k6 run "/t/$1.js"; }
k6 browse && k6 browse
k6 last-item
k6 checkout && k6 checkout
```

The second file lifts the rate limits, because k6 sends everything from one address. For the run without the
cache, set `CACHE_TYPE=none` in `.env` and start the stack again. With Docker Desktop, replace `--network host`
with `-e API=http://host.docker.internal:8080`.

The load tests change the stock of the products they buy. `docker compose down -v` resets everything.
