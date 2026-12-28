package dev.meridian.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class NotificationStore {

    static final int MAX_EMAIL_TRIES = 8;

    record Notification(UUID id, UUID orderId, String title, String body, Instant readAt, Instant createdAt) {
    }

    record PendingEmail(UUID id, String email, UUID orderId, String title, String body) {
    }

    private final JdbcClient jdbc;

    NotificationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void add(UUID customerId, String email, UUID orderId, String title, String body) {
        jdbc.sql("""
                        INSERT INTO notifications (id, customer_id, email, order_id, title, body)
                        VALUES (:id, :customerId, :email, :orderId, :title, :body)
                        """)
                .param("id", UUID.randomUUID()).param("customerId", customerId).param("email", email)
                .param("orderId", orderId).param("title", title).param("body", body).update();
    }

    List<Notification> latest(UUID customerId) {
        return jdbc.sql("""
                        SELECT id, order_id, title, body, read_at, created_at FROM notifications
                        WHERE customer_id = :customerId ORDER BY created_at DESC LIMIT 20
                        """)
                .param("customerId", customerId).query(Notification.class).list();
    }

    void markAllRead(UUID customerId) {
        jdbc.sql("UPDATE notifications SET read_at = now() WHERE customer_id = :customerId AND read_at IS NULL")
                .param("customerId", customerId).update();
    }

    Optional<PendingEmail> lockNextUnsent() {
        return jdbc.sql("""
                        SELECT id, email, order_id, title, body FROM notifications
                        WHERE emailed_at IS NULL AND email_tries < :maxTries AND next_email_at <= now()
                        ORDER BY created_at LIMIT 1 FOR UPDATE SKIP LOCKED
                        """)
                .param("maxTries", MAX_EMAIL_TRIES).query(PendingEmail.class).optional();
    }

    void markEmailed(UUID id) {
        jdbc.sql("UPDATE notifications SET emailed_at = now() WHERE id = :id").param("id", id).update();
    }

    /** Waits 5s after the first failure and doubles from there. */
    void postponeEmail(UUID id) {
        jdbc.sql("""
                        UPDATE notifications
                        SET email_tries = email_tries + 1,
                            next_email_at = now() + interval '5 seconds' * power(2, email_tries)
                        WHERE id = :id
                        """)
                .param("id", id).update();
    }
}
