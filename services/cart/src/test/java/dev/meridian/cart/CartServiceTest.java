package dev.meridian.cart;

import static org.assertj.core.api.Assertions.assertThat;

import dev.meridian.cart.CartService.Item;
import dev.meridian.cart.CartService.Owner;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
class CartServiceTest {

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @Autowired
    CartService carts;

    @Autowired
    StringRedisTemplate template;

    private final Owner guest = Owner.guest(UUID.randomUUID());
    private final Owner customer = Owner.customer(UUID.randomUUID());
    private final UUID lamp = UUID.randomUUID();
    private final UUID mug = UUID.randomUUID();

    @Test
    void quickClicksAllCount() {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 8; i++) {
                pool.submit(() -> carts.add(guest, lamp, 1));
            }
        }
        assertThat(carts.items(guest)).containsExactly(new Item(lamp, 8));
    }

    @Test
    void stopsAtTenOfOneProduct() {
        carts.add(guest, lamp, 7);
        carts.add(guest, lamp, 7);
        assertThat(carts.items(guest)).containsExactly(new Item(lamp, 10));
    }

    @Test
    void signingInAddsTheGuestCart() {
        carts.add(guest, lamp, 2);
        carts.add(guest, mug, 1);
        carts.add(customer, lamp, 1);

        carts.merge(guest, customer);

        assertThat(carts.items(customer)).containsExactlyInAnyOrder(new Item(lamp, 3), new Item(mug, 1));
        assertThat(carts.items(guest)).isEmpty();
    }

    @Test
    void mergingIntoAFullCartDoesNotCountAnythingTwice() {
        for (int i = 0; i < 29; i++) {
            carts.add(customer, UUID.randomUUID(), 1);
        }
        carts.add(guest, lamp, 2);
        carts.add(guest, mug, 2);

        carts.merge(guest, customer);
        carts.merge(guest, customer);

        assertThat(carts.items(customer)).hasSize(30).filteredOn(item -> item.quantity() == 2).hasSize(1);
        assertThat(carts.items(guest)).hasSize(1);
    }

    @Test
    void guestCartsExpireAfterAWeek() {
        carts.add(guest, lamp, 1);
        assertThat(template.getExpire(guest.key())).isBetween(7 * 86_400L - 60, 7 * 86_400L);
    }
}
