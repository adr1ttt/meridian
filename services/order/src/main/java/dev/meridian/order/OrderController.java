package dev.meridian.order;

import dev.meridian.common.contracts.CancelReason;
import dev.meridian.common.web.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
class OrderController {

    static final int MAX_QUANTITY = 10;

    record Item(@NotNull UUID productId, @Min(1) @Max(MAX_QUANTITY) int quantity) {
    }

    record Address(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Size(max = 120) String line1,
            @Size(max = 120) String line2,
            @NotBlank @Size(max = 80) String city,
            @NotBlank @Size(max = 20) String postcode,
            @NotBlank @Size(max = 60) String country) {
    }

    record PlaceOrder(@NotEmpty @Size(max = 30) List<@NotNull @Valid Item> items, @NotNull @Valid Address address) {
    }

    record OrderView(UUID id, String number, OrderStatus status, CancelReason cancelReason, String currency,
                     long subtotalCents, long shippingCents, long totalCents, String customerName,
                     String customerEmail, Address address, List<Order.Line> lines, List<Order.Step> history,
                     Order.Invoice invoice, Instant holdExpiresAt, Instant createdAt) {
    }

    record Overview(List<OrderRepository.Totals> totals, List<OrderRepository.Summary> latest) {
    }

    private final OrderService service;
    private final OrderSaga saga;
    private final OrderRepository orders;

    OrderController(OrderService service, OrderSaga saga, OrderRepository orders) {
        this.service = service;
        this.saga = saga;
        this.orders = orders;
    }

    // 202: the order is saved, but stock has not been checked yet.
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    OrderView place(@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
                    @Valid @RequestBody PlaceOrder request, @AuthenticationPrincipal Jwt jwt) {
        return view(service.place(CurrentUser.from(jwt), idempotencyKey, request));
    }

    @GetMapping
    List<OrderRepository.Summary> mine(@AuthenticationPrincipal Jwt jwt) {
        return orders.byCustomer(CurrentUser.from(jwt).id());
    }

    @GetMapping("/{id}")
    OrderView get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return view(service.ownedBy(id, CurrentUser.from(jwt), isAdmin(jwt)));
    }

    @PostMapping("/{id}/cancel")
    @ResponseStatus(HttpStatus.ACCEPTED)
    OrderView cancel(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        service.ownedBy(id, CurrentUser.from(jwt), false);
        saga.cancelByCustomer(id);
        return view(orders.find(id).orElseThrow());
    }

    @GetMapping("/overview")
    @PreAuthorize("hasRole('ADMIN')")
    Overview overview() {
        return new Overview(orders.totals(), orders.latest());
    }

    private OrderView view(Order order) {
        return new OrderView(order.id(), order.number(), order.status(), order.cancelReason(), order.currency(),
                order.subtotalCents(), order.shippingCents(), order.totalCents(), order.customerName(),
                order.customerEmail(),
                new Address(order.shipName(), order.shipLine1(), order.shipLine2(), order.shipCity(),
                        order.shipPostcode(), order.shipCountry()),
                orders.lines(order.id()), orders.steps(order.id()), orders.invoice(order.id()).orElse(null),
                order.holdExpiresAt(), order.createdAt());
    }

    private static boolean isAdmin(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        return roles != null && roles.contains("ADMIN");
    }
}
