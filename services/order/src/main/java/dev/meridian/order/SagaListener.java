package dev.meridian.order;

import dev.meridian.common.contracts.InventoryEvent;
import dev.meridian.common.contracts.PaymentEvent;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.Inbox;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class SagaListener {

    private final Inbox inbox;
    private final OrderSaga saga;

    SagaListener(Inbox inbox, OrderSaga saga) {
        this.inbox = inbox;
        this.saga = saga;
    }

    @KafkaListener(topics = Topics.INVENTORY_EVENTS)
    void onInventoryEvent(String body) {
        inbox.handle(body, InventoryEvent.class, event -> {
            switch (event) {
                case InventoryEvent.Reserved reserved -> saga.stockReserved(reserved.orderId());
                case InventoryEvent.Rejected rejected -> saga.stockRejected(rejected.orderId());
            }
        });
    }

    @KafkaListener(topics = Topics.PAYMENT_EVENTS)
    void onPaymentEvent(String body) {
        inbox.handle(body, PaymentEvent.class, event -> {
            switch (event) {
                case PaymentEvent.Opened opened -> saga.paymentOpened(opened.orderId());
                case PaymentEvent.Succeeded succeeded -> saga.paymentSucceeded(succeeded);
                case PaymentEvent.Failed failed -> saga.paymentFailed(failed.orderId());
                case PaymentEvent.Cancelled cancelled -> saga.paymentCancelled(cancelled.orderId());
            }
        });
    }
}
