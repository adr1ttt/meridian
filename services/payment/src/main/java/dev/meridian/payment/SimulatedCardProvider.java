package dev.meridian.payment;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Stands in for a real card processor. The token alone decides the outcome. */
@Component
class SimulatedCardProvider implements CardProvider {

    static final Map<String, String> TEST_CARDS = Map.of(
            "tok_visa", "Visa 4242",
            "tok_mastercard", "Mastercard 4444",
            "tok_declined", "Visa 0002",
            "tok_no_funds", "Visa 9995");

    private final PaymentProperties properties;

    SimulatedCardProvider(PaymentProperties properties) {
        this.properties = properties;
    }

    @Override
    public Result charge(UUID attemptId, long amountCents, String currency, String cardToken) {
        try {
            Thread.sleep(properties.providerLatency());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while charging", e);
        }
        // The same attempt always gets the same answer and reference, so repeating a call is harmless.
        return switch (cardToken) {
            case "tok_declined" -> new Result(false, null, "The card was declined");
            case "tok_no_funds" -> new Result(false, null, "The card has insufficient funds");
            default -> new Result(true, "ch_" + attemptId.toString().replace("-", "").substring(0, 20), null);
        };
    }
}
