package dev.meridian.order;

public enum OrderStatus {
    /** Waiting for the inventory service. */
    PENDING,
    /** Stock is held, the payment is not open yet. */
    STOCK_RESERVED,
    AWAITING_PAYMENT,
    CONFIRMED,
    /** Asked the payment service to cancel. A payment that was already going through can still win. */
    CANCELLING,
    CANCELLED
}
