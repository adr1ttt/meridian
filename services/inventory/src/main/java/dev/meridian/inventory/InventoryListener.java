package dev.meridian.inventory;

import dev.meridian.common.contracts.InventoryCommand;
import dev.meridian.common.contracts.InventoryEvent;
import dev.meridian.common.contracts.Topics;
import dev.meridian.common.messaging.Inbox;
import dev.meridian.common.messaging.Outbox;
import java.util.List;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class InventoryListener {

    private final Inbox inbox;
    private final Outbox outbox;
    private final StockService stock;

    InventoryListener(Inbox inbox, Outbox outbox, StockService stock) {
        this.inbox = inbox;
        this.outbox = outbox;
        this.stock = stock;
    }

    @KafkaListener(topics = Topics.INVENTORY_COMMANDS)
    void onCommand(String body) {
        inbox.handle(body, InventoryCommand.class, command -> {
            switch (command) {
                case InventoryCommand.Reserve reserve -> reserve(reserve);
                case InventoryCommand.Commit commit -> stock.commit(commit.orderId());
                case InventoryCommand.Release release -> stock.release(release.orderId());
            }
        });
    }

    private void reserve(InventoryCommand.Reserve command) {
        List<UUID> unavailable = stock.reserve(command.orderId(), command.lines());
        outbox.send(Topics.INVENTORY_EVENTS, unavailable.isEmpty()
                ? new InventoryEvent.Reserved(command.orderId())
                : new InventoryEvent.Rejected(command.orderId(), unavailable));
    }
}
