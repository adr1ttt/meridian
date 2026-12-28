package dev.meridian.payment;

import dev.meridian.common.web.ApiException;
import dev.meridian.common.web.CurrentUser;
import dev.meridian.payment.PaymentStore.Attempt;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments/{orderId}")
class PaymentController {

    record PayRequest(@NotBlank String cardToken) {
    }

    record AttemptView(UUID id, String card, String status, String declineReason, String reference) {

        static AttemptView of(Attempt attempt) {
            return new AttemptView(attempt.id(), SimulatedCardProvider.TEST_CARDS.get(attempt.cardToken()),
                    attempt.status(), attempt.declineReason(), attempt.reference());
        }
    }

    record PaymentView(String status, long amountCents, String currency, int attemptsLeft, List<AttemptView> attempts) {
    }

    private final PaymentService payments;
    private final PaymentStore store;
    private final PaymentProperties properties;

    PaymentController(PaymentService payments, PaymentStore store, PaymentProperties properties) {
        this.payments = payments;
        this.store = store;
        this.properties = properties;
    }

    /** 200 when the attempt is finished, 202 when an identical request is still running. */
    @PostMapping
    ResponseEntity<AttemptView> pay(
            @PathVariable UUID orderId,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody PayRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        if (!SimulatedCardProvider.TEST_CARDS.containsKey(request.cardToken())) {
            throw ApiException.unprocessable("unknown_card", "Use one of the test cards");
        }
        Attempt attempt = payments.pay(orderId, CurrentUser.from(jwt).id(), idempotencyKey, request.cardToken());
        return ResponseEntity
                .status(attempt.isProcessing() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(AttemptView.of(attempt));
    }

    @GetMapping
    PaymentView get(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
        var payment = store.find(orderId)
                .filter(found -> found.customerId().equals(CurrentUser.from(jwt).id()))
                .orElseThrow(() -> ApiException.notFound("Payment"));
        var attempts = store.attempts(orderId).stream().map(AttemptView::of).toList();
        return new PaymentView(payment.status(), payment.amountCents(), payment.currency(),
                Math.max(0, properties.maxAttempts() - attempts.size()), attempts);
    }
}
