package dev.meridian.order;

import dev.meridian.common.web.ApiException;
import dev.meridian.common.web.CurrentUser;
import dev.meridian.order.CatalogueClient.CatalogueItem;
import dev.meridian.order.OrderController.Address;
import dev.meridian.order.OrderController.PlaceOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;
    private final OrderSaga saga;
    private final CatalogueClient catalogue;
    private final OrderProperties properties;
    private final TransactionTemplate transaction;

    OrderService(OrderRepository orders, OrderSaga saga, CatalogueClient catalogue, OrderProperties properties,
                 TransactionTemplate transaction) {
        this.orders = orders;
        this.saga = saga;
        this.catalogue = catalogue;
        this.properties = properties;
        this.transaction = transaction;
    }

    /** Repeating a request with the same key returns the first order instead of placing another. */
    Order place(CurrentUser customer, String idempotencyKey, PlaceOrder request) {
        Map<UUID, Integer> quantities = request.items().stream().collect(Collectors.toMap(
                OrderController.Item::productId, OrderController.Item::quantity, Integer::sum, TreeMap::new));
        if (quantities.values().stream().anyMatch(quantity -> quantity > OrderController.MAX_QUANTITY)) {
            throw ApiException.unprocessable("too_many", "An order can have up to "
                    + OrderController.MAX_QUANTITY + " of each product");
        }
        String requestHash = hash(quantities + "|" + request.address());

        Optional<Order> existing = orders.findByIdempotencyKey(customer.id(), idempotencyKey);
        if (existing.isPresent()) {
            return sameRequest(existing.get(), requestHash);
        }

        // Outside the transaction, so a slow catalogue does not tie up database connections.
        List<Order.Line> lines = price(quantities);

        boolean inserted = Boolean.TRUE.equals(transaction.execute(status -> {
            Order order = newOrder(customer, request.address(), requestHash, lines);
            if (!orders.insert(order, idempotencyKey, lines)) {
                return false;
            }
            saga.start(order.id(), lines);
            return true;
        }));
        if (!inserted) {
            log.info("Two identical checkouts arrived together, keeping the first");
        }
        return sameRequest(orders.findByIdempotencyKey(customer.id(), idempotencyKey).orElseThrow(), requestHash);
    }

    Order ownedBy(UUID orderId, CurrentUser customer, boolean admin) {
        return orders.find(orderId)
                .filter(order -> admin || order.customerId().equals(customer.id()))
                .orElseThrow(() -> ApiException.notFound("Order"));
    }

    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.SECONDS)
    void cancelExpired() {
        int count = saga.cancelExpired();
        if (count > 0) {
            log.info("Cancelling {} orders that ran out of time", count);
        }
    }

    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.SECONDS)
    void resendUnanswered() {
        saga.resendUnanswered();
    }

    private List<Order.Line> price(Map<UUID, Integer> quantities) {
        Map<UUID, CatalogueItem> items = catalogue.find(quantities.keySet());
        if (!items.keySet().containsAll(quantities.keySet())) {
            throw ApiException.unprocessable("product_unavailable", "Something in your cart is no longer sold");
        }
        return quantities.entrySet().stream().map(entry -> {
            CatalogueItem item = items.get(entry.getKey());
            return new Order.Line(item.id(), item.slug(), item.name(), item.image(), item.priceCents(),
                    entry.getValue());
        }).toList();
    }

    private Order newOrder(CurrentUser customer, Address address, String requestHash, List<Order.Line> lines) {
        long subtotal = lines.stream().mapToLong(line -> line.unitPriceCents() * line.quantity()).sum();
        long shipping = subtotal >= properties.freeShippingFromCents() ? 0 : properties.shippingCents();
        return new Order(UUID.randomUUID(), orders.nextOrderNumber(), customer.id(), customer.email(), customer.name(),
                requestHash, OrderStatus.PENDING, null, properties.currency(), subtotal, shipping, subtotal + shipping,
                address.name(), address.line1(), address.line2(), address.city(), address.postcode(),
                address.country(), null, null);
    }

    private static Order sameRequest(Order order, String requestHash) {
        if (!order.requestHash().equals(requestHash)) {
            throw ApiException.unprocessable("idempotency_key_reused",
                    "This idempotency key was already used for a different order");
        }
        return order;
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
