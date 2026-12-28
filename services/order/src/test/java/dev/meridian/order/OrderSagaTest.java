package dev.meridian.order;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import dev.meridian.common.contracts.CancelReason;
import dev.meridian.common.contracts.InventoryEvent;
import dev.meridian.common.contracts.Message;
import dev.meridian.common.contracts.PaymentEvent;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.Envelope;
import dev.meridian.common.messaging.MessageCodec;
import dev.meridian.common.web.ApiException;
import dev.meridian.common.web.CurrentUser;
import dev.meridian.order.CatalogueClient.CatalogueItem;
import dev.meridian.order.OrderController.Address;
import dev.meridian.order.OrderController.Item;
import dev.meridian.order.OrderController.PlaceOrder;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against real Kafka and PostgreSQL. The test plays the inventory and payment services. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class OrderSagaTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Container
    @ServiceConnection
    static final KafkaContainer kafkaBroker = new KafkaContainer("apache/kafka:4.1.0");

    private static final UUID LAMP = UUID.randomUUID();
    private static final Address ADDRESS = new Address("Ada", "1 Harbour Street", null, "Lisbon", "1100", "Portugal");

    @Autowired
    OrderService service;

    @Autowired
    OrderSaga saga;

    @Autowired
    OrderRepository orders;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    ConsumerFactory<String, String> consumers;

    @Autowired
    MessageCodec codec;

    @MockitoBean
    CatalogueClient catalogue;

    private final CurrentUser customer = new CurrentUser(UUID.randomUUID(), "ada@example.com", "Ada");

    @BeforeEach
    void catalogueHasOneLamp() {
        when(catalogue.find(any())).thenReturn(
                Map.of(LAMP, new CatalogueItem(LAMP, "lamp", "Lamp", "/lamp.webp", 5_000, true)));
    }

    @Test
    void paidOrderIsConfirmedWithAnInvoice() {
        Order order = reachPayment();

        publish(Topics.PAYMENT_EVENTS, new PaymentEvent.Succeeded(order.id(), "ch_1", "Visa 4242"));

        waitFor(order, OrderStatus.CONFIRMED);
        assertThat(orders.invoice(order.id())).get().extracting(Order.Invoice::paymentReference).isEqualTo("ch_1");
        assertThat(sent(order)).containsExactly("ReserveStock", "OpenPayment", "CommitStock", "OrderConfirmed");
        assertThat(orders.steps(order.id())).extracting(Order.Step::step)
                .containsExactly("PLACED", "STOCK_RESERVED", "PAID", "CONFIRMED");
    }

    @Test
    void failedPaymentGivesTheStockBack() {
        Order order = reachPayment();

        publish(Topics.PAYMENT_EVENTS, new PaymentEvent.Failed(order.id(), "The card was declined"));

        waitFor(order, OrderStatus.CANCELLED);
        assertThat(orders.find(order.id()).orElseThrow().cancelReason()).isEqualTo(CancelReason.PAYMENT_FAILED);
        assertThat(sent(order)).containsExactly("ReserveStock", "OpenPayment", "ReleaseStock", "OrderCancelled");
    }

    @Test
    void soldOutOrderIsCancelledWithoutTouchingPayment() {
        Order order = place("key");

        publish(Topics.INVENTORY_EVENTS, new InventoryEvent.Rejected(order.id(), List.of(LAMP)));

        waitFor(order, OrderStatus.CANCELLED);
        assertThat(sent(order)).containsExactly("ReserveStock", "OrderCancelled");
    }

    @Test
    void redeliveredMessageIsHandledOnce() {
        Order order = reachPayment();
        var paid = envelope(new PaymentEvent.Succeeded(order.id(), "ch_1", "Visa 4242"));

        for (int i = 0; i < 3; i++) {
            kafka.send(Topics.PAYMENT_EVENTS, order.id().toString(), codec.encode(paid)).join();
        }
        waitFor(order, OrderStatus.CONFIRMED);

        await().during(Duration.ofSeconds(1)).atMost(5, SECONDS).untilAsserted(() ->
                assertThat(sent(order)).filteredOn("OrderConfirmed"::equals).hasSize(1));
    }

    @Test
    void expiredHoldIsCancelledOnceThePaymentServiceAgrees() {
        Order order = reachPayment();
        jdbc.sql("UPDATE orders SET hold_expires_at = now() - interval '1 minute' WHERE id = :id")
                .param("id", order.id()).update();

        waitFor(order, OrderStatus.CANCELLING);
        assertThat(sent(order)).doesNotContain("ReleaseStock").endsWith("CancelPayment");

        publish(Topics.PAYMENT_EVENTS, new PaymentEvent.Cancelled(order.id()));
        waitFor(order, OrderStatus.CANCELLED);
        assertThat(orders.find(order.id()).orElseThrow().cancelReason()).isEqualTo(CancelReason.HOLD_EXPIRED);
        assertThat(sent(order)).contains("ReleaseStock");
    }

    @Test
    void paymentThatWonTheRaceKeepsTheOrder() {
        Order order = reachPayment();
        saga.cancelByCustomer(order.id());

        publish(Topics.PAYMENT_EVENTS, new PaymentEvent.Succeeded(order.id(), "ch_1", "Visa 4242"));

        waitFor(order, OrderStatus.CONFIRMED);
        assertThat(orders.find(order.id()).orElseThrow().cancelReason()).isNull();
        assertThat(sent(order)).doesNotContain("ReleaseStock");
    }

    @Test
    void asksAgainWhenAnotherServiceStaysSilent() {
        Order order = place("key");
        jdbc.sql("UPDATE orders SET resend_at = now() - interval '1 second' WHERE id = :id")
                .param("id", order.id()).update();

        saga.resendUnanswered();
        saga.resendUnanswered();

        assertThat(sent(order)).containsExactly("ReserveStock", "ReserveStock");
    }

    @Test
    void stockHeldForACancelledOrderIsGivenBack() {
        Order order = place("key");
        publish(Topics.INVENTORY_EVENTS, new InventoryEvent.Rejected(order.id(), List.of(LAMP)));
        publish(Topics.INVENTORY_EVENTS, new InventoryEvent.Reserved(order.id()));

        await().atMost(20, SECONDS).untilAsserted(() -> assertThat(sent(order)).endsWith("ReleaseStock"));
        assertThat(orders.find(order.id()).orElseThrow().status()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void splittingAProductAcrossLinesDoesNotLiftTheLimit() {
        var greedy = new PlaceOrder(List.of(new Item(LAMP, 6), new Item(LAMP, 6)), ADDRESS);

        assertThatThrownBy(() -> service.place(customer, "key", greedy)).isInstanceOf(ApiException.class);
    }

    @Test
    void doubleClickedCheckoutPlacesOneOrder() throws Exception {
        List<UUID> ids = new ArrayList<>();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Order>> clicks = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                clicks.add(pool.submit(() -> place("same-key")));
            }
            for (Future<Order> click : clicks) {
                ids.add(click.get().id());
            }
        }

        assertThat(ids).containsOnly(ids.getFirst());
        assertThat(orders.byCustomer(customer.id())).hasSize(1);
        assertThat(sent(orders.find(ids.getFirst()).orElseThrow())).containsExactly("ReserveStock");
    }

    @Test
    void oneKeyCannotBeUsedForTwoCarts() {
        place("key");
        var other = new PlaceOrder(List.of(new Item(LAMP, 3)), ADDRESS);

        assertThatThrownBy(() -> service.place(customer, "key", other)).isInstanceOf(ApiException.class);
    }

    @Test
    void unreadableMessageIsParkedAndTheNextOneStillWorks() {
        Order order = place("key");
        String key = order.id().toString();
        kafka.send(Topics.INVENTORY_EVENTS, key, "{not json " + key).join();
        publish(Topics.INVENTORY_EVENTS, new InventoryEvent.Reserved(order.id()));

        waitFor(order, OrderStatus.STOCK_RESERVED);

        try (var consumer = consumers.createConsumer("dead-letter-test", "")) {
            consumer.subscribe(List.of(Topics.INVENTORY_EVENTS + Topics.DEAD_LETTER_SUFFIX));
            List<String> parked = new ArrayList<>();
            await().atMost(20, SECONDS).untilAsserted(() -> {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(200))) {
                    parked.add(record.value());
                }
                assertThat(parked).anyMatch(body -> body.contains(key));
            });
        }
    }

    private Order place(String key) {
        return service.place(customer, key, new PlaceOrder(List.of(new Item(LAMP, 2)), ADDRESS));
    }

    private Order reachPayment() {
        Order order = place(UUID.randomUUID().toString());
        publish(Topics.INVENTORY_EVENTS, new InventoryEvent.Reserved(order.id()));
        waitFor(order, OrderStatus.STOCK_RESERVED);
        publish(Topics.PAYMENT_EVENTS, new PaymentEvent.Opened(order.id()));
        waitFor(order, OrderStatus.AWAITING_PAYMENT);
        return order;
    }

    private void publish(String topic, Message message) {
        kafka.send(topic, message.orderId().toString(), codec.encode(envelope(message))).join();
    }

    private static Envelope<Message> envelope(Message message) {
        return new Envelope<>(UUID.randomUUID(), Instant.now(), message);
    }

    private void waitFor(Order order, OrderStatus status) {
        await().atMost(20, SECONDS).untilAsserted(() ->
                assertThat(orders.find(order.id()).orElseThrow().status()).isEqualTo(status));
    }

    private List<String> sent(Order order) {
        return jdbc.sql("SELECT body::json -> 'payload' ->> 'type' FROM outbox WHERE message_key = :id ORDER BY id")
                .param("id", order.id().toString()).query(String.class).list();
    }
}
