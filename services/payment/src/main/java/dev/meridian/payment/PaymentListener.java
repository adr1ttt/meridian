package dev.meridian.payment;

import dev.meridian.common.contracts.PaymentCommand;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.Inbox;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class PaymentListener {

    private final Inbox inbox;
    private final PaymentStore payments;

    PaymentListener(Inbox inbox, PaymentStore payments) {
        this.inbox = inbox;
        this.payments = payments;
    }

    @KafkaListener(topics = Topics.PAYMENT_COMMANDS)
    void onCommand(String body) {
        inbox.handle(body, PaymentCommand.class, command -> {
            switch (command) {
                case PaymentCommand.Open open -> payments.open(open);
                case PaymentCommand.Cancel cancel -> payments.cancel(cancel.orderId());
            }
        });
    }
}
