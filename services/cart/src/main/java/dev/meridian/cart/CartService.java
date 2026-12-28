package dev.meridian.cart;

import dev.meridian.common.web.ApiException;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** A cart is one Redis hash of product id to quantity. It expires when nobody touches it. */
@Service
public class CartService {

    static final int MAX_QUANTITY = 10;
    private static final int MAX_LINES = 30;

    public record Item(UUID productId, int quantity) {
    }

    public record Owner(String key, boolean guest) {

        static Owner customer(UUID id) {
            return new Owner("cart:customer:" + id, false);
        }

        static Owner guest(UUID id) {
            return new Owner("cart:guest:" + id, true);
        }
    }

    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hash;
    private final CartProperties properties;

    CartService(StringRedisTemplate redis, CartProperties properties) {
        this.redis = redis;
        this.hash = redis.opsForHash();
        this.properties = properties;
    }

    public List<Item> items(Owner owner) {
        return hash.entries(owner.key()).entrySet().stream()
                .map(entry -> new Item(UUID.fromString(entry.getKey()), Integer.parseInt(entry.getValue())))
                .sorted((a, b) -> a.productId().compareTo(b.productId()))
                .toList();
    }

    public void add(Owner owner, UUID productId, int quantity) {
        requireRoom(owner, productId);
        // HINCRBY is atomic, so two quick clicks both count.
        long total = hash.increment(owner.key(), productId.toString(), quantity);
        if (total > MAX_QUANTITY) {
            hash.put(owner.key(), productId.toString(), String.valueOf(MAX_QUANTITY));
        }
        touch(owner);
    }

    public void set(Owner owner, UUID productId, int quantity) {
        requireRoom(owner, productId);
        hash.put(owner.key(), productId.toString(), String.valueOf(quantity));
        touch(owner);
    }

    public void remove(Owner owner, Collection<UUID> productIds) {
        if (!productIds.isEmpty()) {
            hash.delete(owner.key(), productIds.stream().map(UUID::toString).toArray());
        }
    }

    /** Moves a guest's cart into their account after they sign in. Lines that do not fit stay behind. */
    public void merge(Owner guest, Owner customer) {
        for (Item item : items(guest)) {
            // Deleting first decides who moves the line if two sign-ins merge the same cart.
            if (hasRoom(customer, item.productId()) && hash.delete(guest.key(), item.productId().toString()) == 1) {
                add(customer, item.productId(), item.quantity());
            }
        }
    }

    private boolean hasRoom(Owner owner, UUID productId) {
        return hash.size(owner.key()) < MAX_LINES || hash.hasKey(owner.key(), productId.toString());
    }

    private void requireRoom(Owner owner, UUID productId) {
        if (!hasRoom(owner, productId)) {
            throw ApiException.unprocessable("cart_full", "A cart holds up to " + MAX_LINES + " different products");
        }
    }

    private void touch(Owner owner) {
        Duration ttl = owner.guest() ? properties.guestTtl() : properties.customerTtl();
        redis.expire(owner.key(), ttl);
    }
}
