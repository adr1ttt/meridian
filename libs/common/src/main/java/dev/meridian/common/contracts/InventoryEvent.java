package dev.meridian.common.contracts;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.List;
import java.util.UUID;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = InventoryEvent.Reserved.class, name = "StockReserved"),
        @JsonSubTypes.Type(value = InventoryEvent.Rejected.class, name = "StockRejected")
})
public sealed interface InventoryEvent extends Message {

    record Reserved(UUID orderId) implements InventoryEvent {
    }

    record Rejected(UUID orderId, List<UUID> unavailable) implements InventoryEvent {
    }
}
