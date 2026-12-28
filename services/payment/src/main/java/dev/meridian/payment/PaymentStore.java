package dev.meridian.payment;

import dev.meridian.common.contracts.PaymentCommand;
import dev.meridian.common.contracts.PaymentEvent;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.Outbox;
import dev.meridian.common.web.ApiException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * State changes of a payment. Each method locks the payment row first, so a payment, a repeated click
 * and a cancellation for the same order are handled strictly one after another.
 */
@Repository
class PaymentStore {

    record Payment(UUID orderId, UUID customerId, long amountCents, String currency, String status,
                   boolean cancelRequested) {
    }

    record Attempt(UUID id, UUID orderId, String idempotencyKey, String cardToken, String status,
                   String declineReason, String reference) {

        boolean isProcessing() {
            return status.equals("PROCESSING");
        }
    }

    /** {@code isNew} tells the caller whether it is the one that has to charge the card. */
    record Claim(Payment payment, Attempt attempt, boolean isNew) {
    }

    private final JdbcClient jdbc;
    private final Outbox outbox;
    private final PaymentProperties properties;

    PaymentStore(JdbcClient jdbc, Outbox outbox, PaymentProperties properties) {
        this.jdbc = jdbc;
        this.outbox = outbox;
        this.properties = properties;
    }

    @Transactional
    void open(PaymentCommand.Open command) {
        jdbc.sql("""
                        INSERT INTO payments (order_id, customer_id, amount_cents, currency, status)
                        VALUES (:orderId, :customerId, :amountCents, :currency, 'OPEN')
                        ON CONFLICT DO NOTHING
                        """)
                .paramSource(command).update();
        outbox.send(Topics.PAYMENT_EVENTS, new PaymentEvent.Opened(command.orderId()));
    }

    @Transactional
    void cancel(UUID orderId) {
        Payment payment = lock(orderId).orElseThrow(() -> new IllegalStateException("No payment for " + orderId));
        switch (payment.status()) {
            case "OPEN" -> markCancelled(orderId);
            // Money may be moving right now. finish() decides once the provider has answered.
            case "PROCESSING" -> jdbc.sql("UPDATE payments SET cancel_requested = TRUE WHERE order_id = :orderId")
                    .param("orderId", orderId).update();
            // Already settled. Say so again, in case the order service never got the first answer.
            case "SUCCEEDED" -> announceSuccess(attempts(orderId).stream()
                    .filter(attempt -> attempt.status().equals("SUCCEEDED")).findFirst().orElseThrow());
            case "FAILED" -> outbox.send(Topics.PAYMENT_EVENTS,
                    new PaymentEvent.Failed(orderId, attempts(orderId).getLast().declineReason()));
            case "CANCELLED" -> outbox.send(Topics.PAYMENT_EVENTS, new PaymentEvent.Cancelled(orderId));
            default -> throw new IllegalStateException("Unknown payment status " + payment.status());
        }
    }

    @Transactional
    Claim claim(UUID orderId, UUID customerId, String idempotencyKey, String cardToken) {
        Payment payment = lock(orderId)
                .filter(found -> found.customerId().equals(customerId))
                .orElseThrow(() -> ApiException.notFound("Payment"));

        Optional<Attempt> repeated = attempts(orderId).stream()
                .filter(attempt -> attempt.idempotencyKey().equals(idempotencyKey))
                .findFirst();
        if (repeated.isPresent()) {
            if (!repeated.get().cardToken().equals(cardToken)) {
                throw ApiException.unprocessable("idempotency_key_reused",
                        "This idempotency key was already used with a different card");
            }
            return new Claim(payment, repeated.get(), false);
        }

        switch (payment.status()) {
            case "OPEN" -> {
            }
            case "PROCESSING" -> throw ApiException.conflict("payment_in_progress",
                    "Another payment for this order is being processed");
            case "SUCCEEDED" -> throw ApiException.conflict("already_paid", "This order is already paid");
            default -> throw ApiException.conflict("payment_closed", "This order can no longer be paid");
        }

        UUID attemptId = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO payment_attempts (id, order_id, idempotency_key, card_token, status)
                        VALUES (:id, :orderId, :key, :card, 'PROCESSING')
                        """)
                .param("id", attemptId).param("orderId", orderId)
                .param("key", idempotencyKey).param("card", cardToken).update();
        setStatus(orderId, "PROCESSING");
        return new Claim(payment, attempt(attemptId), true);
    }

    @Transactional
    Attempt finish(UUID attemptId, CardProvider.Result result) {
        UUID orderId = attempt(attemptId).orderId();
        Payment payment = lock(orderId).orElseThrow();
        int updated = jdbc.sql("""
                        UPDATE payment_attempts
                        SET status = :status, reference = :reference, decline_reason = :reason, finished_at = now()
                        WHERE id = :id AND status = 'PROCESSING'
                        """)
                .param("status", result.approved() ? "SUCCEEDED" : "DECLINED")
                .param("reference", result.reference())
                .param("reason", result.declineReason())
                .param("id", attemptId).update();
        Attempt attempt = attempt(attemptId);
        if (updated == 0) {
            return attempt; // the recovery job got here first
        }

        if (result.approved()) {
            setStatus(orderId, "SUCCEEDED");
            announceSuccess(attempt);
        } else if (payment.cancelRequested()) {
            markCancelled(orderId);
        } else if (attempts(orderId).size() >= properties.maxAttempts()) {
            setStatus(orderId, "FAILED");
            outbox.send(Topics.PAYMENT_EVENTS, new PaymentEvent.Failed(orderId, result.declineReason()));
        } else {
            setStatus(orderId, "OPEN");
        }
        return attempt;
    }

    /** Attempts whose process died between charging the card and saving the answer. */
    List<Attempt> stuckAttempts(Duration olderThan) {
        return jdbc.sql("""
                        SELECT * FROM payment_attempts
                        WHERE status = 'PROCESSING' AND created_at < now() - make_interval(secs => :seconds)
                        """)
                .param("seconds", olderThan.toSeconds()).query(Attempt.class).list();
    }

    Optional<Payment> find(UUID orderId) {
        return jdbc.sql("SELECT * FROM payments WHERE order_id = :orderId")
                .param("orderId", orderId).query(Payment.class).optional();
    }

    List<Attempt> attempts(UUID orderId) {
        return jdbc.sql("SELECT * FROM payment_attempts WHERE order_id = :orderId ORDER BY created_at")
                .param("orderId", orderId).query(Attempt.class).list();
    }

    Attempt attempt(UUID id) {
        return jdbc.sql("SELECT * FROM payment_attempts WHERE id = :id").param("id", id).query(Attempt.class).single();
    }

    private Optional<Payment> lock(UUID orderId) {
        return jdbc.sql("SELECT * FROM payments WHERE order_id = :orderId FOR UPDATE")
                .param("orderId", orderId).query(Payment.class).optional();
    }

    private void announceSuccess(Attempt attempt) {
        outbox.send(Topics.PAYMENT_EVENTS, new PaymentEvent.Succeeded(attempt.orderId(), attempt.reference(),
                SimulatedCardProvider.TEST_CARDS.get(attempt.cardToken())));
    }

    private void markCancelled(UUID orderId) {
        setStatus(orderId, "CANCELLED");
        outbox.send(Topics.PAYMENT_EVENTS, new PaymentEvent.Cancelled(orderId));
    }

    private void setStatus(UUID orderId, String status) {
        jdbc.sql("UPDATE payments SET status = :status, updated_at = now() WHERE order_id = :orderId")
                .param("status", status).param("orderId", orderId).update();
    }
}
