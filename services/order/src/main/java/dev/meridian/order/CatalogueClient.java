package dev.meridian.order;

import dev.meridian.common.web.ApiException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/** Looks up names and prices, so an order never trusts a price sent by the browser. */
@Component
class CatalogueClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogueClient.class);

    record CatalogueItem(UUID id, String slug, String name, String image, long priceCents, boolean active) {
    }

    private final RestClient http;
    private final CircuitBreaker breaker;
    private final RetryTemplate retry = new RetryTemplate(RetryPolicy.builder()
            .maxRetries(2)
            .delay(Duration.ofMillis(150))
            .multiplier(2)
            .jitter(Duration.ofMillis(50))
            .includes(ResourceAccessException.class, HttpServerErrorException.class)
            .build());

    CatalogueClient(RestClient.Builder http, CircuitBreakerFactory<?, ?> breakers, OrderProperties properties) {
        this.http = http.baseUrl(properties.productUrl()).build();
        this.breaker = breakers.create("catalogue");
    }

    Map<UUID, CatalogueItem> find(Collection<UUID> productIds) {
        return breaker.run(() -> retry.invoke(() -> fetch(productIds)), failure -> {
            log.warn("Catalogue lookup failed: {}", failure.toString());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "catalogue_unavailable",
                    "We could not check prices right now. Your cart is safe, try again in a moment.");
        });
    }

    private Map<UUID, CatalogueItem> fetch(Collection<UUID> productIds) {
        CatalogueItem[] items = http.get()
                .uri(uri -> uri.path("/api/products/batch").queryParam("ids", List.copyOf(productIds)).build())
                .retrieve()
                .body(CatalogueItem[].class);
        return Arrays.stream(items == null ? new CatalogueItem[0] : items)
                .filter(CatalogueItem::active)
                .collect(Collectors.toMap(CatalogueItem::id, item -> item));
    }
}
