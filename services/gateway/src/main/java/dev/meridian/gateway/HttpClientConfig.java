package dev.meridian.gateway;

import io.micrometer.observation.ObservationPredicate;
import java.time.Duration;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;

@Configuration
class HttpClientConfig {

    /** Health checks and metric scrapes would bury the traces of real requests. */
    @Bean
    ObservationPredicate skipActuator() {
        return (name, context) -> !(context instanceof ServerRequestObservationContext request)
                || request.getCarrier() == null
                || !request.getCarrier().getPath().value().startsWith("/actuator");
    }

    // Docker hands out DNS records with a ten minute TTL. Without a cap, the gateway keeps calling the old
    // address of a service that was just redeployed.
    @Bean
    HttpClientCustomizer shortDnsCache() {
        return client -> client.resolver(dns -> dns.cacheMaxTimeToLive(Duration.ofSeconds(5)));
    }
}
