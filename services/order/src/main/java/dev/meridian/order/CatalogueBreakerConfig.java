package dev.meridian.order;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import java.time.Duration;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class CatalogueBreakerConfig {

    // Three tries of up to two seconds each, plus the pauses between them, have to fit in the time limit.
    @Bean
    Customizer<Resilience4JCircuitBreakerFactory> catalogueBreaker() {
        var breaker = CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(5))
                .build();
        var limit = TimeLimiterConfig.custom().timeoutDuration(Duration.ofSeconds(8)).build();
        return factory -> factory.configure(
                builder -> builder.circuitBreakerConfig(breaker).timeLimiterConfig(limit), "catalogue");
    }
}
