package dev.meridian.order;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("meridian.order")
public record OrderProperties(String productUrl, Duration hold, String currency, long shippingCents,
                              long freeShippingFromCents) {
}
