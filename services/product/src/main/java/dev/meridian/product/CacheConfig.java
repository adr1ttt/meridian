package dev.meridian.product;

import java.time.Duration;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

@Configuration
@EnableCaching
class CacheConfig implements CachingConfigurer {

    static final String PRODUCTS = "products";
    static final String LISTS = "product-lists";

    @Bean
    RedisCacheManagerBuilderCustomizer cacheTypes() {
        return builder -> builder
                .withCacheConfiguration(PRODUCTS, jsonCache(Product.class, Duration.ofMinutes(10)))
                .withCacheConfiguration(LISTS, jsonCache(ProductPage.class, Duration.ofMinutes(1)));
    }

    private static <T> RedisCacheConfiguration jsonCache(Class<T> type, Duration ttl) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .prefixCacheNameWith("catalogue:")
                .serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(type)));
    }

    // If Redis is down the shop gets slower, but it stays open.
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
