package dev.meridian.cart;

import dev.meridian.cart.CartService.Item;
import dev.meridian.cart.CartService.Owner;
import dev.meridian.common.web.ApiException;
import dev.meridian.common.web.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
class CartController {

    private static final String GUEST_HEADER = "X-Guest-Id";

    record Cart(List<Item> items) {
    }

    record NewItem(@NotNull UUID productId, @Min(1) @Max(CartService.MAX_QUANTITY) int quantity) {
    }

    record Quantity(@Min(1) @Max(CartService.MAX_QUANTITY) int quantity) {
    }

    private final CartService carts;

    CartController(CartService carts) {
        this.carts = carts;
    }

    @GetMapping
    Cart get(@AuthenticationPrincipal Jwt jwt, @RequestHeader(name = GUEST_HEADER, required = false) UUID guestId) {
        return cart(owner(jwt, guestId));
    }

    @PostMapping("/items")
    Cart add(@AuthenticationPrincipal Jwt jwt, @RequestHeader(name = GUEST_HEADER, required = false) UUID guestId,
             @Valid @RequestBody NewItem item) {
        Owner owner = owner(jwt, guestId);
        carts.add(owner, item.productId(), item.quantity());
        return cart(owner);
    }

    @PutMapping("/items/{productId}")
    Cart set(@AuthenticationPrincipal Jwt jwt, @RequestHeader(name = GUEST_HEADER, required = false) UUID guestId,
             @PathVariable UUID productId, @Valid @RequestBody Quantity request) {
        Owner owner = owner(jwt, guestId);
        carts.set(owner, productId, request.quantity());
        return cart(owner);
    }

    @DeleteMapping("/items/{productId}")
    Cart remove(@AuthenticationPrincipal Jwt jwt, @RequestHeader(name = GUEST_HEADER, required = false) UUID guestId,
                @PathVariable UUID productId) {
        Owner owner = owner(jwt, guestId);
        carts.remove(owner, List.of(productId));
        return cart(owner);
    }

    @PostMapping("/merge")
    Cart merge(@AuthenticationPrincipal Jwt jwt, @RequestHeader(GUEST_HEADER) UUID guestId) {
        Owner customer = owner(jwt, null);
        carts.merge(Owner.guest(guestId), customer);
        return cart(customer);
    }

    private Cart cart(Owner owner) {
        return new Cart(carts.items(owner));
    }

    private static Owner owner(Jwt jwt, UUID guestId) {
        if (jwt != null) {
            return Owner.customer(CurrentUser.from(jwt).id());
        }
        if (guestId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "no_cart_owner", "Sign in or send " + GUEST_HEADER);
        }
        return Owner.guest(guestId);
    }
}
