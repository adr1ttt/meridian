package dev.meridian.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import dev.meridian.common.contracts.PaymentCommand;
import dev.meridian.common.web.ApiException;
import dev.meridian.payment.PaymentStore.Attempt;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false",
        "meridian.outbox.poll-ms=3600000",
        "meridian.payment.provider-latency=50ms",
        "meridian.payment.stuck-after=0s"
})
class PaymentServiceTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    PaymentService payments;

    @Autowired
    PaymentStore store;

    @MockitoSpyBean
    CardProvider provider;

    @Autowired
    JdbcClient jdbc;

    private final UUID order = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();

    @Test
    void repeatedClicksChargeTheCardOnce() throws Exception {
        open();

        List<Attempt> answers = atOnce(20, i -> payments.pay(order, customer, "click", "tok_visa"));

        assertThat(answers).extracting(Attempt::id).containsOnly(answers.getFirst().id());
        verify(provider, times(1)).charge(any(), anyLong(), any(), any());
        assertThat(events()).containsExactly("PaymentOpened", "PaymentSucceeded");
    }

    @Test
    void tabsWithDifferentKeysStillPayOnce() throws Exception {
        open();

        List<Attempt> answers = atOnce(20, i -> {
            try {
                return payments.pay(order, customer, "tab-" + i, "tok_visa");
            } catch (ApiException e) {
                return null;
            }
        });

        assertThat(answers).filteredOn(answer -> answer != null).hasSize(1);
        verify(provider, times(1)).charge(any(), anyLong(), any(), any());
    }

    @Test
    void oneKeyCannotBeUsedForTwoCards() {
        open();
        payments.pay(order, customer, "key", "tok_declined");

        assertThatThrownBy(() -> payments.pay(order, customer, "key", "tok_visa"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("idempotency_key_reused"));
    }

    @Test
    void aDeclineLeavesRoomForAnotherCard() {
        open();

        assertThat(payments.pay(order, customer, "1", "tok_declined").status()).isEqualTo("DECLINED");
        assertThat(payments.pay(order, customer, "2", "tok_visa").status()).isEqualTo("SUCCEEDED");
    }

    @Test
    void thirdDeclineEndsThePayment() {
        open();
        for (String key : List.of("1", "2", "3")) {
            payments.pay(order, customer, key, "tok_no_funds");
        }

        assertThat(events()).containsExactly("PaymentOpened", "PaymentFailed");
        assertThatThrownBy(() -> payments.pay(order, customer, "4", "tok_visa")).isInstanceOf(ApiException.class);
    }

    @Test
    void aPaymentAlreadyGoingThroughBeatsACancellation() {
        open();
        doAnswer(call -> {
            store.cancel(order);
            return call.callRealMethod();
        }).when(provider).charge(any(), anyLong(), any(), any());

        payments.pay(order, customer, "key", "tok_visa");

        assertThat(events()).containsExactly("PaymentOpened", "PaymentSucceeded");
    }

    @Test
    void aCancellationWinsWhenThatPaymentIsDeclined() {
        open();
        doAnswer(call -> {
            store.cancel(order);
            return call.callRealMethod();
        }).when(provider).charge(any(), anyLong(), any(), any());

        payments.pay(order, customer, "key", "tok_declined");

        assertThat(events()).containsExactly("PaymentOpened", "PaymentCancelled");
    }

    @Test
    void cancellingASettledPaymentRepeatsTheOutcome() {
        open();
        payments.pay(order, customer, "key", "tok_visa");

        store.cancel(order);

        assertThat(events()).containsExactly("PaymentOpened", "PaymentSucceeded", "PaymentSucceeded");
    }

    @Test
    void anAttemptLeftBehindByACrashIsFinishedLater() {
        open();
        doThrow(new IllegalStateException("process died")).doCallRealMethod()
                .when(provider).charge(any(), anyLong(), any(), any());
        assertThatThrownBy(() -> payments.pay(order, customer, "key", "tok_visa"))
                .isInstanceOf(IllegalStateException.class);

        payments.recoverStuckAttempts();

        assertThat(store.find(order).orElseThrow().status()).isEqualTo("SUCCEEDED");
    }

    @Test
    void otherCustomersCannotSeeThePayment() {
        open();

        assertThatThrownBy(() -> payments.pay(order, UUID.randomUUID(), "key", "tok_visa"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("not_found"));
    }

    private void open() {
        store.open(new PaymentCommand.Open(order, customer, 12_900, "USD"));
    }

    private List<String> events() {
        return jdbc.sql("SELECT body::json -> 'payload' ->> 'type' FROM outbox WHERE message_key = :order ORDER BY id")
                .param("order", order.toString()).query(String.class).list();
    }

    private static <T> List<T> atOnce(int count, IntFunction<T> task) throws InterruptedException, ExecutionException {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(pool.submit(() -> task.apply(index)));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
