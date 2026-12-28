package dev.meridian.common.messaging;

import dev.meridian.common.contracts.Topics;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Arrays;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.transaction.TransactionException;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration(afterName = {
        "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"
})
@ConditionalOnClass(KafkaTemplate.class)
public class MessagingAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(MessagingAutoConfiguration.class);
    private static final int PARTITIONS = 3;

    @Bean
    MessageCodec messageCodec(JsonMapper json) {
        return new MessageCodec(json);
    }

    @Bean
    KafkaAdmin.NewTopics topics() {
        String[] names = {
                Topics.INVENTORY_COMMANDS, Topics.INVENTORY_EVENTS,
                Topics.PAYMENT_COMMANDS, Topics.PAYMENT_EVENTS, Topics.ORDER_EVENTS
        };
        return new KafkaAdmin.NewTopics(Arrays.stream(names)
                .flatMap(name -> Stream.of(name, name + Topics.DEAD_LETTER_SUFFIX))
                .map(name -> TopicBuilder.name(name).partitions(PARTITIONS).build())
                .toArray(NewTopic[]::new));
    }

    // An outage is waited out: parking a "payment succeeded" because the database was away for a minute
    // would strand a paid order. Anything else gets five tries and then goes to the dead letter topic.
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka, MeterRegistry metrics) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka, (record, e) -> {
            log.error("Giving up on {} offset {}, moving it to the dead letter topic",
                    record.topic(), record.offset(), e);
            metrics.counter("meridian.dead.letters", "topic", record.topic()).increment();
            return new TopicPartition(record.topic() + Topics.DEAD_LETTER_SUFFIX, record.partition());
        });
        var fiveTries = new ExponentialBackOff(500, 2);
        fiveTries.setMaxAttempts(5);
        var untilItWorks = new ExponentialBackOff(500, 2);
        untilItWorks.setMaxInterval(10_000);
        var handler = new DefaultErrorHandler(recoverer, fiveTries);
        handler.setBackOffFunction((record, e) -> isOutage(e) ? untilItWorks : fiveTries);
        // Bad JSON will not get better with retries.
        handler.addNotRetryableExceptions(JacksonException.class, IllegalArgumentException.class);
        return handler;
    }

    private static boolean isOutage(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof DataAccessResourceFailureException
                    || cause instanceof TransientDataAccessException
                    || cause instanceof RecoverableDataAccessException
                    || cause instanceof TransactionException) {
                return true;
            }
        }
        return false;
    }
}
