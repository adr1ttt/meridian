package dev.meridian.order;

import dev.meridian.common.contracts.CancelReason;
import dev.meridian.common.contracts.InventoryCommand;
import dev.meridian.common.contracts.OrderEvent;
import dev.meridian.common.contracts.PaymentCommand;
import dev.meridian.common.contracts.PaymentEvent;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.Outbox;
import dev.meridian.common.web.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drives an order from reservation to payment to confirmation, and undoes the reservation when it cannot
 * finish. Every step locks the order, checks the state it expects, then queues the next command.
 *
 * <p>Whether an order was paid or cancelled is decided by the payment service, never here. That is why a
 * cancellation first goes through CANCELLING.
 */
@Component
@Transactional
class OrderSaga {

    private static final Logger log = LoggerFactory.getLogger(OrderSaga.class);

    private static final String FINISHED = "meridian.orders.finished";

    private final OrderRepository orders;
    private final Outbox outbox;
    private final OrderProperties properties;
    private final MeterRegistry metrics;

    OrderSaga(OrderRepository orders, Outbox outbox, OrderProperties properties, MeterRegistry metrics) {
        this.orders = orders;
        this.outbox = outbox;
        this.properties = properties;
        this.metrics = metrics;
        // Registered up front, so the dashboard sees the very first order as a change from zero.
        metrics.counter(FINISHED, "outcome", "CONFIRMED");
        for (CancelReason reason : CancelReason.values()) {
            metrics.counter(FINISHED, "outcome", reason.name());
        }
    }

    void start(UUID orderId, List<Order.Line> lines) {
        orders.addStep(orderId, "PLACED");
        reserve(orderId, lines);
    }

    void stockReserved(UUID orderId) {
        Order order = orders.lock(orderId);
        if (order.status() == OrderStatus.CANCELLED) {
            // A repeated Reserve found stock after the first one was turned down. Nobody wants it any more.
            outbox.send(Topics.INVENTORY_COMMANDS, new InventoryCommand.Release(orderId));
            return;
        }
        if (!expect(order, "StockReserved", OrderStatus.PENDING)) {
            return;
        }
        orders.setStatus(orderId, OrderStatus.STOCK_RESERVED);
        orders.setHoldExpiry(orderId, Instant.now().plus(properties.hold()));
        orders.addStep(orderId, "STOCK_RESERVED");
        openPayment(order);
    }

    void stockRejected(UUID orderId) {
        Order order = orders.lock(orderId);
        if (expect(order, "StockRejected", OrderStatus.PENDING)) {
            cancelled(order, CancelReason.OUT_OF_STOCK);
        }
    }

    void paymentOpened(UUID orderId) {
        Order order = orders.lock(orderId);
        if (expect(order, "PaymentOpened", OrderStatus.STOCK_RESERVED)) {
            orders.setStatus(orderId, OrderStatus.AWAITING_PAYMENT);
        }
    }

    void paymentSucceeded(PaymentEvent.Succeeded payment) {
        Order order = orders.lock(payment.orderId());
        if (!expect(order, "PaymentSucceeded", OrderStatus.AWAITING_PAYMENT, OrderStatus.CANCELLING)) {
            return;
        }
        orders.setStatus(order.id(), OrderStatus.CONFIRMED);
        orders.setCancelReason(order.id(), null);
        orders.addStep(order.id(), "PAID");
        String invoice = orders.createInvoice(order.id(), payment.reference(), payment.card());
        orders.addStep(order.id(), "CONFIRMED");
        count("CONFIRMED");
        outbox.send(Topics.INVENTORY_COMMANDS, new InventoryCommand.Commit(order.id()));
        outbox.send(Topics.ORDER_EVENTS, new OrderEvent.Confirmed(order.id(), order.number(), invoice,
                customer(order),
                orders.lines(order.id()).stream()
                        .map(line -> new OrderEvent.Line(
                                line.productId(), line.name(), line.quantity(), line.unitPriceCents()))
                        .toList(),
                order.totalCents(), order.currency()));
    }

    void paymentFailed(UUID orderId) {
        Order order = orders.lock(orderId);
        if (expect(order, "PaymentFailed", OrderStatus.AWAITING_PAYMENT, OrderStatus.CANCELLING)) {
            releaseStock(order);
            cancelled(order, CancelReason.PAYMENT_FAILED);
        }
    }

    void paymentCancelled(UUID orderId) {
        Order order = orders.lock(orderId);
        if (expect(order, "PaymentCancelled", OrderStatus.CANCELLING)) {
            releaseStock(order);
            cancelled(order, order.cancelReason());
        }
    }

    void cancelByCustomer(UUID orderId) {
        Order order = orders.lock(orderId);
        if (order.status() == OrderStatus.CANCELLING || order.status() == OrderStatus.CANCELLED) {
            return;
        }
        if (order.status() != OrderStatus.AWAITING_PAYMENT) {
            throw ApiException.conflict("not_cancellable", "This order can no longer be cancelled");
        }
        requestCancel(order, CancelReason.CUSTOMER_REQUEST);
    }

    int cancelExpired() {
        List<Order> expired = orders.lockExpired(100);
        expired.forEach(order -> requestCancel(order, CancelReason.HOLD_EXPIRED));
        return expired.size();
    }

    /** Every receiver answers a repeated command the way it answered the first one. */
    void resendUnanswered() {
        for (Order order : orders.lockUnanswered(100)) {
            log.warn("No answer for order {} in state {}, asking again", order.number(), order.status());
            switch (order.status()) {
                case PENDING -> reserve(order.id(), orders.lines(order.id()));
                case STOCK_RESERVED -> openPayment(order);
                case CANCELLING -> {
                    openPayment(order);
                    outbox.send(Topics.PAYMENT_COMMANDS, new PaymentCommand.Cancel(order.id()));
                }
                default -> throw new IllegalStateException("Nothing to resend in " + order.status());
            }
        }
    }

    private void reserve(UUID orderId, List<Order.Line> lines) {
        outbox.send(Topics.INVENTORY_COMMANDS, new InventoryCommand.Reserve(orderId, lines.stream()
                .map(line -> new InventoryCommand.Line(line.productId(), line.quantity()))
                .toList()));
    }

    private void openPayment(Order order) {
        outbox.send(Topics.PAYMENT_COMMANDS, new PaymentCommand.Open(
                order.id(), order.customerId(), order.totalCents(), order.currency()));
    }

    private void requestCancel(Order order, CancelReason reason) {
        orders.setStatus(order.id(), OrderStatus.CANCELLING);
        orders.setCancelReason(order.id(), reason);
        outbox.send(Topics.PAYMENT_COMMANDS, new PaymentCommand.Cancel(order.id()));
    }

    private void releaseStock(Order order) {
        outbox.send(Topics.INVENTORY_COMMANDS, new InventoryCommand.Release(order.id()));
        orders.addStep(order.id(), "STOCK_RELEASED");
    }

    private void cancelled(Order order, CancelReason reason) {
        orders.setStatus(order.id(), OrderStatus.CANCELLED);
        orders.setCancelReason(order.id(), reason);
        orders.addStep(order.id(), "CANCELLED");
        count(reason.name());
        outbox.send(Topics.ORDER_EVENTS,
                new OrderEvent.Cancelled(order.id(), order.number(), customer(order), reason));
    }

    private void count(String outcome) {
        metrics.counter(FINISHED, "outcome", outcome).increment();
    }

    private static OrderEvent.Customer customer(Order order) {
        return new OrderEvent.Customer(order.customerId(), order.customerEmail(), order.customerName());
    }

    private static boolean expect(Order order, String event, OrderStatus... allowed) {
        if (List.of(allowed).contains(order.status())) {
            return true;
        }
        log.warn("Ignoring {} for order {} in state {}", event, order.number(), order.status());
        return false;
    }
}
