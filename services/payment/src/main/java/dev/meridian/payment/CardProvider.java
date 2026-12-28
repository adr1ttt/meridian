package dev.meridian.payment;

import java.util.UUID;

public interface CardProvider {

    record Result(boolean approved, String reference, String declineReason) {
    }

    /** Charging twice with the same attempt id must return the first result, not a second charge. */
    Result charge(UUID attemptId, long amountCents, String currency, String cardToken);
}
