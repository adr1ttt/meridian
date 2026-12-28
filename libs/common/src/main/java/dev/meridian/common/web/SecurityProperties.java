package dev.meridian.common.web;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Paths that need no token, split by whether only reads are open or every method is. */
@ConfigurationProperties("meridian.security")
public record SecurityProperties(@DefaultValue List<String> publicReads, @DefaultValue List<String> publicPaths) {
}
