package dev.meridian.order;

import dev.meridian.common.contracts.CancelReason;
import dev.meridian.order.Order.Invoice;
import dev.meridian.order.Order.Line;
import dev.meridian.order.Order.Step;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class OrderRepository {

    record Summary(UUID id, String number, OrderStatus status, String customerName, long totalCents, String currency,
                   int items, String image, Instant createdAt) {
    }

    record Totals(OrderStatus status, long orders, long totalCents) {
    }

    private static final String SUMMARY = """
            SELECT o.id, o.number, o.status, o.customer_name, o.total_cents, o.currency, o.created_at,
                   (SELECT sum(quantity) FROM order_lines l WHERE l.order_id = o.id) AS items,
                   (SELECT image FROM order_lines l WHERE l.order_id = o.id
                    ORDER BY unit_price_cents DESC LIMIT 1) AS image
            FROM orders o
            """;

    private final JdbcClient jdbc;

    OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    String nextOrderNumber() {
        return "M-" + jdbc.sql("SELECT nextval('order_numbers')").query(Long.class).single();
    }

    /** Returns false when this customer already used the idempotency key. */
    boolean insert(Order order, String idempotencyKey, List<Line> lines) {
        int inserted = jdbc.sql("""
                        INSERT INTO orders (id, number, customer_id, customer_email, customer_name, idempotency_key,
                                            request_hash, status, currency, subtotal_cents, shipping_cents, total_cents,
                                            ship_name, ship_line1, ship_line2, ship_city, ship_postcode, ship_country)
                        VALUES (:id, :number, :customerId, :customerEmail, :customerName, :key,
                                :requestHash, 'PENDING', :currency, :subtotal, :shipping, :total,
                                :shipName, :shipLine1, :shipLine2, :shipCity, :shipPostcode, :shipCountry)
                        ON CONFLICT (customer_id, idempotency_key) DO NOTHING
                        """)
                .param("id", order.id()).param("number", order.number())
                .param("customerId", order.customerId())
                .param("customerEmail", order.customerEmail()).param("customerName", order.customerName())
                .param("key", idempotencyKey).param("requestHash", order.requestHash())
                .param("currency", order.currency()).param("subtotal", order.subtotalCents())
                .param("shipping", order.shippingCents()).param("total", order.totalCents())
                .param("shipName", order.shipName()).param("shipLine1", order.shipLine1())
                .param("shipLine2", order.shipLine2()).param("shipCity", order.shipCity())
                .param("shipPostcode", order.shipPostcode()).param("shipCountry", order.shipCountry())
                .update();
        if (inserted == 0) {
            return false;
        }
        for (Line line : lines) {
            jdbc.sql("""
                            INSERT INTO order_lines (order_id, product_id, slug, name, image, unit_price_cents, quantity)
                            VALUES (:orderId, :productId, :slug, :name, :image, :price, :quantity)
                            """)
                    .param("orderId", order.id()).param("productId", line.productId()).param("slug", line.slug())
                    .param("name", line.name()).param("image", line.image())
                    .param("price", line.unitPriceCents()).param("quantity", line.quantity()).update();
        }
        return true;
    }

    Optional<Order> find(UUID id) {
        return jdbc.sql("SELECT * FROM orders WHERE id = :id").param("id", id).query(Order.class).optional();
    }

    Optional<Order> findByIdempotencyKey(UUID customerId, String key) {
        return jdbc.sql("SELECT * FROM orders WHERE customer_id = :customerId AND idempotency_key = :key")
                .param("customerId", customerId).param("key", key).query(Order.class).optional();
    }

    Order lock(UUID id) {
        return jdbc.sql("SELECT * FROM orders WHERE id = :id FOR UPDATE").param("id", id).query(Order.class)
                .optional().orElseThrow(() -> new IllegalStateException("No order " + id));
    }

    /** Unpaid orders past their hold. SKIP LOCKED leaves alone any order that is changing right now. */
    List<Order> lockExpired(int limit) {
        return jdbc.sql("""
                        SELECT * FROM orders
                        WHERE status IN ('STOCK_RESERVED', 'AWAITING_PAYMENT') AND hold_expires_at < now()
                        ORDER BY hold_expires_at LIMIT :limit FOR UPDATE SKIP LOCKED
                        """)
                .param("limit", limit).query(Order.class).list();
    }

    /** Orders waiting for another service that has been silent for a minute. */
    List<Order> lockUnanswered(int limit) {
        List<Order> unanswered = jdbc.sql("""
                        SELECT * FROM orders
                        WHERE status IN ('PENDING', 'STOCK_RESERVED', 'CANCELLING') AND resend_at < now()
                        ORDER BY resend_at LIMIT :limit FOR UPDATE SKIP LOCKED
                        """)
                .param("limit", limit).query(Order.class).list();
        unanswered.forEach(order -> setStatus(order.id(), order.status()));
        return unanswered;
    }

    /** Also restarts the clock for {@link #lockUnanswered}. */
    void setStatus(UUID id, OrderStatus status) {
        jdbc.sql("UPDATE orders SET status = :status, resend_at = now() + interval '1 minute' WHERE id = :id")
                .param("status", status.name()).param("id", id).update();
    }

    void setCancelReason(UUID id, CancelReason reason) {
        jdbc.sql("UPDATE orders SET cancel_reason = :reason WHERE id = :id")
                .param("reason", reason == null ? null : reason.name()).param("id", id).update();
    }

    void setHoldExpiry(UUID id, Instant expiresAt) {
        jdbc.sql("UPDATE orders SET hold_expires_at = :expiresAt WHERE id = :id")
                .param("expiresAt", Timestamp.from(expiresAt)).param("id", id).update();
    }

    void addStep(UUID orderId, String step) {
        // clock_timestamp, because several steps can share a transaction and now() would give them one time
        jdbc.sql("INSERT INTO order_history (order_id, step, at) VALUES (:orderId, :step, clock_timestamp())")
                .param("orderId", orderId).param("step", step).update();
    }

    String createInvoice(UUID orderId, String paymentReference, String card) {
        long sequence = jdbc.sql("SELECT nextval('invoice_numbers')").query(Long.class).single();
        String number = "INV-%d-%05d".formatted(Year.now(ZoneOffset.UTC).getValue(), sequence);
        jdbc.sql("""
                        INSERT INTO invoices (order_id, number, payment_reference, card)
                        VALUES (:orderId, :number, :reference, :card)
                        """)
                .param("orderId", orderId).param("number", number)
                .param("reference", paymentReference).param("card", card).update();
        return number;
    }

    List<Line> lines(UUID orderId) {
        return jdbc.sql("SELECT * FROM order_lines WHERE order_id = :orderId ORDER BY name")
                .param("orderId", orderId).query(Line.class).list();
    }

    List<Step> steps(UUID orderId) {
        return jdbc.sql("SELECT step, at FROM order_history WHERE order_id = :orderId ORDER BY id")
                .param("orderId", orderId).query(Step.class).list();
    }

    Optional<Invoice> invoice(UUID orderId) {
        return jdbc.sql("SELECT number, payment_reference, card, issued_at FROM invoices WHERE order_id = :orderId")
                .param("orderId", orderId).query(Invoice.class).optional();
    }

    List<Summary> byCustomer(UUID customerId) {
        return jdbc.sql(SUMMARY + "WHERE o.customer_id = :customerId ORDER BY o.created_at DESC LIMIT 100")
                .param("customerId", customerId).query(Summary.class).list();
    }

    List<Summary> latest() {
        return jdbc.sql(SUMMARY + "ORDER BY o.created_at DESC LIMIT 100").query(Summary.class).list();
    }

    List<Totals> totals() {
        return jdbc.sql("SELECT status, count(*) AS orders, sum(total_cents) AS total_cents FROM orders GROUP BY status")
                .query(Totals.class).list();
    }
}
