package dev.meridian.common.messaging;

import dev.meridian.common.contracts.Message;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queues messages in the same transaction as the state change that caused them.
 * {@link OutboxPublisher} moves them to Kafka afterwards.
 */
public class Outbox {

    private final JdbcClient jdbc;
    private final MessageCodec codec;
    private final Tracer tracer;

    public Outbox(JdbcClient jdbc, MessageCodec codec, Tracer tracer) {
        this.jdbc = jdbc;
        this.codec = codec;
        this.tracer = tracer;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void send(String topic, Message message) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO outbox (message_id, topic, message_key, body, traceparent)
                        VALUES (:id, :topic, :key, :body, :traceparent)
                        """)
                .param("id", id)
                .param("topic", topic)
                .param("key", message.orderId().toString())
                .param("body", codec.encode(new Envelope<>(id, Instant.now(), message)))
                .param("traceparent", traceparent())
                .update();
    }

    // Publishing happens later on another thread, so the trace has to travel with the row.
    private String traceparent() {
        Span span = tracer.currentSpan();
        if (span == null) {
            return null;
        }
        var context = span.context();
        String traceId = "0".repeat(32 - context.traceId().length()) + context.traceId();
        return "00-%s-%s-%s".formatted(
                traceId, context.spanId(), Boolean.TRUE.equals(context.sampled()) ? "01" : "00");
    }
}
