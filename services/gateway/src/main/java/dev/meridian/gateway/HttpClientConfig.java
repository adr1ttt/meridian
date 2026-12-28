package dev.meridian.gateway;

import java.time.Duration;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class HttpClientConfig {

    // Docker hands out DNS records with a ten minute TTL. Without a cap, the gateway keeps calling the old
    // address of a service that was just redeployed.
    @Bean
    HttpClientCustomizer shortDnsCache() {
        return client -> client.resolver(dns -> dns.cacheMaxTimeToLive(Duration.ofSeconds(5)));
    }
}
