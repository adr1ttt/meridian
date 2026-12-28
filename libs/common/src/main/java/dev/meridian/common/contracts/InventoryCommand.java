package dev.meridian.common.contracts;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.List;
import java.util.UUID;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = InventoryCommand.Reserve.class, name = "ReserveStock"),
        @JsonSubTypes.Type(value = InventoryCommand.Commit.class, name = "CommitStock"),
        @JsonSubTypes.Type(value = InventoryCommand.Release.class, name = "ReleaseStock")
})
public sealed interface InventoryCommand extends Message {

    record Reserve(UUID orderId, List<Line> lines) implements InventoryCommand {
    }

    record Commit(UUID orderId) implements InventoryCommand {
    }

    record Release(UUID orderId) implements InventoryCommand {
    }

    record Line(UUID productId, int quantity) {
    }
}
