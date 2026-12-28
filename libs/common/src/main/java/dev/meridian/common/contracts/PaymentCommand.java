package dev.meridian.common.contracts;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.UUID;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = PaymentCommand.Open.class, name = "OpenPayment"),
        @JsonSubTypes.Type(value = PaymentCommand.Cancel.class, name = "CancelPayment")
})
public sealed interface PaymentCommand extends Message {

    record Open(UUID orderId, UUID customerId, long amountCents, String currency) implements PaymentCommand {
    }

    record Cancel(UUID orderId) implements PaymentCommand {
    }
}
