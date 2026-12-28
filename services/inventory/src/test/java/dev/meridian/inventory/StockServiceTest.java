package dev.meridian.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.meridian.common.contracts.InventoryCommand.Line;
import dev.meridian.common.web.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
class StockServiceTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    StockService stock;

    @Autowired
    JdbcClient jdbc;

    @Test
    void hundredBuyersCannotShareTheLastUnit() throws Exception {
        UUID product = productWith(1);

        List<Boolean> won = atOnce(100, i -> stock.reserve(UUID.randomUUID(), List.of(new Line(product, 1))).isEmpty());

        assertThat(won).filteredOn(Boolean::booleanValue).hasSize(1);
        assertThat(level(product).available()).isZero();
    }

    @Test
    void sellsExactlyWhatIsThere() throws Exception {
        UUID product = productWith(30);

        List<Boolean> won = atOnce(100, i -> stock.reserve(UUID.randomUUID(), List.of(new Line(product, 1))).isEmpty());

        assertThat(won).filteredOn(Boolean::booleanValue).hasSize(30);
    }

    @Test
    void ordersThatListProductsInOppositeOrderDoNotDeadlock() throws Exception {
        UUID a = productWith(200);
        UUID b = productWith(200);

        List<Boolean> won = atOnce(100, i -> {
            var lines = i % 2 == 0
                    ? List.of(new Line(a, 1), new Line(b, 1))
                    : List.of(new Line(b, 1), new Line(a, 1));
            return stock.reserve(UUID.randomUUID(), lines).isEmpty();
        });

        assertThat(won).containsOnly(true);
        assertThat(level(a).reserved()).isEqualTo(100);
        assertThat(level(b).reserved()).isEqualTo(100);
    }

    @Test
    void holdsNothingWhenOneProductIsShort() {
        UUID plenty = productWith(10);
        UUID scarce = productWith(1);

        var unavailable = stock.reserve(UUID.randomUUID(), List.of(new Line(plenty, 2), new Line(scarce, 2)));

        assertThat(unavailable).containsExactly(scarce);
        assertThat(level(plenty).reserved()).isZero();
    }

    @Test
    void askingTwiceForTheSameOrderHoldsTheStockOnce() {
        UUID product = productWith(5);
        UUID order = UUID.randomUUID();

        assertThat(stock.reserve(order, List.of(new Line(product, 2)))).isEmpty();
        assertThat(stock.reserve(order, List.of(new Line(product, 2)))).isEmpty();

        assertThat(level(product).reserved()).isEqualTo(2);
    }

    @Test
    void releasingTwiceReturnsTheUnitsOnce() {
        UUID product = productWith(5);
        UUID kept = UUID.randomUUID();
        UUID dropped = UUID.randomUUID();
        stock.reserve(kept, List.of(new Line(product, 2)));
        stock.reserve(dropped, List.of(new Line(product, 2)));

        stock.release(dropped);
        stock.release(dropped);

        assertThat(level(product).reserved()).isEqualTo(2);
    }

    @Test
    void aSoldReservationCannotBeReleased() {
        UUID product = productWith(5);
        UUID order = UUID.randomUUID();
        stock.reserve(order, List.of(new Line(product, 2)));

        stock.commit(order);
        stock.release(order);

        assertThat(level(product)).isEqualTo(new StockService.Level(product, 3, 0));
    }

    @Test
    void stockCannotDropBelowWhatIsOnHold() {
        UUID product = productWith(5);
        stock.reserve(UUID.randomUUID(), List.of(new Line(product, 3)));

        assertThatThrownBy(() -> stock.setOnHand(product, 2)).isInstanceOf(ApiException.class);
        assertThat(stock.setOnHand(product, 3).available()).isZero();
    }

    @Test
    void theDatabaseItselfRefusesToOversell() {
        UUID product = productWith(1);

        assertThatThrownBy(() -> jdbc.sql("UPDATE stock SET reserved = 2 WHERE product_id = :id")
                .param("id", product).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID productWith(int units) {
        UUID id = UUID.randomUUID();
        stock.setOnHand(id, units);
        return id;
    }

    private StockService.Level level(UUID product) {
        return stock.levels(List.of(product)).getFirst();
    }

    interface Attempt {
        boolean run(int index);
    }

    private static List<Boolean> atOnce(int count, Attempt attempt) throws Exception {
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(pool.submit((Callable<Boolean>) () -> {
                    gate.await();
                    return attempt.run(index);
                }));
            }
            gate.countDown();
            List<Boolean> results = new ArrayList<>();
            for (var future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
