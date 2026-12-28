package dev.meridian.order;

import dev.meridian.common.contracts.CancelReason;
import java.time.Instant;
import java.util.UUID;

public record Order(UUID id, String number, UUID customerId, String customerEmail, String customerName,
                    String requestHash, OrderStatus status, CancelReason cancelReason, String currency,
                    long subtotalCents, long shippingCents, long totalCents, String shipName, String shipLine1,
                    String shipLine2, String shipCity, String shipPostcode, String shipCountry,
                    Instant holdExpiresAt, Instant createdAt) {

    public record Line(UUID productId, String slug, String name, String image, long unitPriceCents, int quantity) {
    }

    public record Step(String step, Instant at) {
    }

    public record Invoice(String number, String paymentReference, String card, Instant issuedAt) {
    }
}
