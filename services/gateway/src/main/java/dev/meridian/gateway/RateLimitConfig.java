package dev.meridian.gateway;

import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class RateLimitConfig {

    /** Signed-in users get their own bucket, everyone else shares one per IP address. */
    @Bean
    KeyResolver clientKey(@Value("${meridian.trusted-proxies:1}") int trustedProxies) {
        // Counting from the right means a client cannot spoof its way into a fresh bucket.
        var addresses = XForwardedRemoteAddressResolver.maxTrustedIndex(trustedProxies);
        return exchange -> exchange.getPrincipal()
                .map(Principal::getName)
                .map(name -> "user:" + name)
                .defaultIfEmpty("ip:" + addresses.resolve(exchange).getAddress().getHostAddress());
    }
}
