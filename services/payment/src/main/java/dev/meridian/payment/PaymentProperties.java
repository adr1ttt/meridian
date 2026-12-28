package dev.meridian.payment;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("meridian.payment")
public record PaymentProperties(int maxAttempts, Duration providerLatency, Duration stuckAfter) {
}
