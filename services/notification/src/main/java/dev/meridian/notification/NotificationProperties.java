package dev.meridian.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("meridian.notification")
public record NotificationProperties(String from, String storeUrl) {
}
