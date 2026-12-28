package dev.meridian.common.contracts;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.UUID;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = PaymentEvent.Opened.class, name = "PaymentOpened"),
        @JsonSubTypes.Type(value = PaymentEvent.Succeeded.class, name = "PaymentSucceeded"),
        @JsonSubTypes.Type(value = PaymentEvent.Failed.class, name = "PaymentFailed"),
        @JsonSubTypes.Type(value = PaymentEvent.Cancelled.class, name = "PaymentCancelled")
})
public sealed interface PaymentEvent extends Message {

    record Opened(UUID orderId) implements PaymentEvent {
    }

    record Succeeded(UUID orderId, String reference, String card) implements PaymentEvent {
    }

    record Failed(UUID orderId, String reason) implements PaymentEvent {
    }

    record Cancelled(UUID orderId) implements PaymentEvent {
    }
}
