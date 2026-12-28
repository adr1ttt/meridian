package dev.meridian.common.messaging;

import dev.meridian.common.contracts.Message;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Kafka may deliver a message twice. The handler and the "seen" marker commit together, so it runs once. */
public class Inbox {

    private static final Logger log = LoggerFactory.getLogger(Inbox.class);

    private final JdbcClient jdbc;
    private final MessageCodec codec;

    public Inbox(JdbcClient jdbc, MessageCodec codec) {
        this.jdbc = jdbc;
        this.codec = codec;
    }

    @Transactional
    public <T extends Message> void handle(String body, Class<T> family, Consumer<T> handler) {
        Envelope<T> envelope = codec.decode(body, family);
        int inserted = jdbc.sql("INSERT INTO inbox (message_id) VALUES (:id) ON CONFLICT DO NOTHING")
                .param("id", envelope.id())
                .update();
        if (inserted == 0) {
            log.info("Skipping duplicate message {}", envelope.id());
            return;
        }
        handler.accept(envelope.payload());
    }
}
