package dev.meridian.common.messaging;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int BATCH_SIZE = 200;
    private static final long LOCK_ID = 7_310_001L;

    private record Row(long id, String topic, String messageKey, String body, String traceparent) {
    }

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;

    public OutboxPublisher(JdbcClient jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate transaction,
                           MeterRegistry metrics) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = transaction;
        Gauge.builder("meridian.outbox.pending", this::pending)
                .description("Messages saved but not yet sent to Kafka")
                .register(metrics);
    }

    @Scheduled(fixedDelayString = "${meridian.outbox.poll-ms:100}")
    void publish() {
        try {
            while (Boolean.TRUE.equals(transaction.execute(status -> publishBatch()))) {
                log.debug("Outbox batch was full, reading the next one");
            }
        } catch (Exception e) {
            // Nothing was marked as published, so the next run sends the same rows again.
            log.warn("Outbox publish failed, will retry: {}", e.toString());
        }
    }

    private long pending() {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Long.class).single();
    }

    private boolean publishBatch() {
        // One publisher at a time per database, otherwise two instances could reorder an order's messages.
        boolean locked = jdbc.sql("SELECT pg_try_advisory_xact_lock(:id)")
                .param("id", LOCK_ID).query(Boolean.class).single();
        if (!locked) {
            return false;
        }
        List<Row> rows = jdbc.sql("""
                        SELECT id, topic, message_key, body, traceparent
                        FROM outbox WHERE published_at IS NULL ORDER BY id LIMIT :limit
                        """)
                .param("limit", BATCH_SIZE).query(Row.class).list();
        if (rows.isEmpty()) {
            return false;
        }
        List<CompletableFuture<?>> sends = new ArrayList<>();
        for (Row row : rows) {
            var record = new ProducerRecord<>(row.topic(), row.messageKey(), row.body());
            if (row.traceparent() != null) {
                record.headers().add("traceparent", row.traceparent().getBytes(StandardCharsets.UTF_8));
            }
            sends.add(kafka.send(record));
        }
        CompletableFuture.allOf(sends.toArray(CompletableFuture[]::new)).orTimeout(15, TimeUnit.SECONDS).join();
        jdbc.sql("UPDATE outbox SET published_at = now() WHERE id IN (:ids)")
                .param("ids", rows.stream().map(Row::id).toList())
                .update();
        return rows.size() == BATCH_SIZE;
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void purge() {
        jdbc.sql("DELETE FROM outbox WHERE published_at < now() - interval '7 days'").update();
        jdbc.sql("DELETE FROM inbox WHERE received_at < now() - interval '30 days'").update();
    }
}
