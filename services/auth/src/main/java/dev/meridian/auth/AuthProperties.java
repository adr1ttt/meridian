package dev.meridian.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("meridian.auth")
public record AuthProperties(Duration accessTokenTtl, Duration refreshTokenTtl, boolean demoUsers) {
}
