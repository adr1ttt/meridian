package dev.meridian.common.contracts;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.List;
import java.util.UUID;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = OrderEvent.Confirmed.class, name = "OrderConfirmed"),
        @JsonSubTypes.Type(value = OrderEvent.Cancelled.class, name = "OrderCancelled")
})
public sealed interface OrderEvent extends Message {

    record Confirmed(UUID orderId, String orderNumber, String invoiceNumber, Customer customer,
                     List<Line> lines, long totalCents, String currency) implements OrderEvent {
    }

    record Cancelled(UUID orderId, String orderNumber, Customer customer, CancelReason reason)
            implements OrderEvent {
    }

    record Customer(UUID id, String email, String name) {
    }

    record Line(UUID productId, String name, int quantity, long unitPriceCents) {
    }
}
