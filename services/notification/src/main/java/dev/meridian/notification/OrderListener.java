package dev.meridian.notification;

import dev.meridian.common.contracts.CancelReason;
import dev.meridian.common.contracts.OrderEvent;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.Inbox;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class OrderListener {

    private final Inbox inbox;
    private final NotificationStore notifications;

    OrderListener(Inbox inbox, NotificationStore notifications) {
        this.inbox = inbox;
        this.notifications = notifications;
    }

    @KafkaListener(topics = Topics.ORDER_EVENTS)
    void onOrderEvent(String body) {
        inbox.handle(body, OrderEvent.class, event -> {
            switch (event) {
                case OrderEvent.Confirmed order -> add(order.customer(), event,
                        "Order " + order.orderNumber() + " is confirmed",
                        "We received your payment. Invoice " + order.invoiceNumber() + " is ready.");
                case OrderEvent.Cancelled order -> add(order.customer(), event,
                        "Order " + order.orderNumber() + " was cancelled", explain(order.reason()));
            }
        });
    }

    private void add(OrderEvent.Customer customer, OrderEvent event, String title, String text) {
        notifications.add(customer.id(), customer.email(), event.orderId(), title, text);
    }

    private static String explain(CancelReason reason) {
        return switch (reason) {
            case OUT_OF_STOCK -> "Something in it sold out before we could reserve it. You were not charged.";
            case PAYMENT_FAILED -> "The payment did not go through. You were not charged.";
            case HOLD_EXPIRED -> "The payment window ran out, so the items went back on sale. You were not charged.";
            case CUSTOMER_REQUEST -> "You cancelled it before paying. You were not charged.";
        };
    }
}
