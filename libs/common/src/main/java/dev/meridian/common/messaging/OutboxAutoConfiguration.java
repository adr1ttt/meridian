package dev.meridian.common.messaging;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@AutoConfiguration(after = MessagingAutoConfiguration.class, afterName = {
        "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration",
        "org.springframework.boot.micrometer.tracing.autoconfigure.MicrometerTracingAutoConfiguration"
})
@ConditionalOnClass({KafkaTemplate.class, JdbcClient.class})
@ConditionalOnBean(JdbcClient.class)
@EnableScheduling
public class OutboxAutoConfiguration {

    @Bean
    Outbox outbox(JdbcClient jdbc, MessageCodec codec, ObjectProvider<Tracer> tracer) {
        return new Outbox(jdbc, codec, tracer.getIfAvailable(() -> Tracer.NOOP));
    }

    @Bean
    Inbox inbox(JdbcClient jdbc, MessageCodec codec) {
        return new Inbox(jdbc, codec);
    }

    @Bean
    OutboxPublisher outboxPublisher(
            JdbcClient jdbc, KafkaTemplate<String, String> kafka, PlatformTransactionManager transactions,
            MeterRegistry metrics) {
        return new OutboxPublisher(jdbc, kafka, new TransactionTemplate(transactions), metrics);
    }
}
