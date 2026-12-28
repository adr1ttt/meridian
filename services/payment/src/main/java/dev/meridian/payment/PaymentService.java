package dev.meridian.payment;

import dev.meridian.payment.PaymentStore.Attempt;
import dev.meridian.payment.PaymentStore.Claim;
import dev.meridian.payment.PaymentStore.Payment;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentStore store;
    private final CardProvider provider;
    private final PaymentProperties properties;

    PaymentService(PaymentStore store, CardProvider provider, PaymentProperties properties) {
        this.store = store;
        this.provider = provider;
        this.properties = properties;
    }

    /**
     * Claims the attempt, charges the card, saves the result. The provider call sits between two short
     * transactions so a slow provider never holds a database lock.
     */
    Attempt pay(UUID orderId, UUID customerId, String idempotencyKey, String cardToken) {
        Claim claim = store.claim(orderId, customerId, idempotencyKey, cardToken);
        return claim.isNew() ? charge(claim.payment(), claim.attempt()) : claim.attempt();
    }

    private Attempt charge(Payment payment, Attempt attempt) {
        var result = provider.charge(attempt.id(), payment.amountCents(), payment.currency(), attempt.cardToken());
        return store.finish(attempt.id(), result);
    }

    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.SECONDS)
    void recoverStuckAttempts() {
        for (Attempt attempt : store.stuckAttempts(properties.stuckAfter())) {
            log.warn("Finishing attempt {} left behind for order {}", attempt.id(), attempt.orderId());
            charge(store.find(attempt.orderId()).orElseThrow(), attempt);
        }
    }
}
