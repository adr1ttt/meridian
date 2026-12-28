package dev.meridian.common.contracts;

import java.util.UUID;

/** Everything on the bus belongs to one order, and the order id is the partition key. */
public interface Message {

    UUID orderId();
}
