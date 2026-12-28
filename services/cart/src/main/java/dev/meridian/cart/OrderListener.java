package dev.meridian.cart;

import dev.meridian.cart.CartService.Owner;
import dev.meridian.common.contracts.OrderEvent;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.MessageCodec;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Takes paid items out of the cart. An unpaid order leaves the cart alone, so nothing has to be put back. */
@Component
class OrderListener {

    private final MessageCodec codec;
    private final CartService carts;

    OrderListener(MessageCodec codec, CartService carts) {
        this.codec = codec;
        this.carts = carts;
    }

    @KafkaListener(topics = Topics.ORDER_EVENTS)
    void onOrderEvent(String body) {
        if (codec.decode(body, OrderEvent.class).payload() instanceof OrderEvent.Confirmed order) {
            carts.remove(Owner.customer(order.customer().id()),
                    order.lines().stream().map(OrderEvent.Line::productId).toList());
        }
    }
}
