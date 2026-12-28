# Technical decisions

**An orchestrated saga instead of services reacting to each other.** With choreography the order flow would
be spread over four services. Here it is one class, `OrderSaga`. The price is that the order service has to
know about stock and payment.

**An outbox instead of sending to Kafka directly.** Saving an order and then sending a message are two
systems. If the process dies between them, the order hangs forever. With the outbox both are one database
transaction. The price is a short delay while the publisher picks the message up, and that a message can arrive
twice, which is what the inbox is for.

**Row locks instead of optimistic locking for stock.** With one unit left and a hundred buyers, optimistic
locking makes most of them fail and retry. A lock makes them wait in line for a few milliseconds each.

**The payment service decides between paid and cancelled.** If the order service cancelled
an order the moment its hold ran out, a payment finishing just then would charge a customer for a cancelled order.

**The card is charged outside the transaction.** A slow provider would otherwise hold a database connection
and a row lock for as long as it takes. The price is the recovery job for attempts that were cut off.

**SQL through `JdbcClient` instead of JPA.** Most of the interesting parts are locks, partial indexes and
`ON CONFLICT`. It is easier to see that they are right when the SQL is on the page.

**JWTs checked in every service.** The gateway checks them first, but a service that trusts whatever arrives is
one wrong port away from open. The public key comes from auth, so there is no shared secret.

**The Next.js server between the browser and the gateway.** It keeps tokens in httpOnly cookies, where a
script on the page cannot read them. The price is one more hop.

**No service registry.** Docker's DNS already finds services by name, and so would Kubernetes. The gateway
keeps an address for five seconds at most, so a restarted container is picked up quickly.

**One Dockerfile for all Java services.** They are built the same way, so a build argument picks the module.
