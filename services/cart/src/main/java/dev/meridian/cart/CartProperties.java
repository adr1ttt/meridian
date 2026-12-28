package dev.meridian.cart;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("meridian.cart")
public record CartProperties(Duration guestTtl, Duration customerTtl) {
}
