package dev.meridian.common.messaging;

import dev.meridian.common.contracts.Topics;
import java.util.Arrays;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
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

    // 0.5s, 1s, 2s, 4s, 8s, then the message is parked on the dead letter topic.
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka, (record, e) -> {
            log.error("Giving up on {} offset {}, moving it to the dead letter topic",
                    record.topic(), record.offset(), e);
            return new TopicPartition(record.topic() + Topics.DEAD_LETTER_SUFFIX, record.partition());
        });
        var backOff = new ExponentialBackOff(500, 2);
        backOff.setMaxAttempts(5);
        var handler = new DefaultErrorHandler(recoverer, backOff);
        // Bad JSON will not get better with retries.
        handler.addNotRetryableExceptions(JacksonException.class, IllegalArgumentException.class);
        return handler;
    }
}
