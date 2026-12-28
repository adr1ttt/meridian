package dev.meridian.inventory;

import dev.meridian.common.contracts.InventoryCommand.Line;
import dev.meridian.common.web.ApiException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockService {

    public record Level(UUID productId, int onHand, int reserved) {

        public int available() {
            return onHand - reserved;
        }
    }

    private final JdbcClient jdbc;

    StockService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Holds every line of the order, or none of them.
     *
     * @return the products that are short; empty when the hold succeeded
     */
    @Transactional
    public List<UUID> reserve(UUID orderId, List<Line> lines) {
        // The order service asks again when it has not heard back for a while.
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM reservations WHERE order_id = :orderId)")
                .param("orderId", orderId).query(Boolean.class).single()) {
            return List.of();
        }
        Map<UUID, Integer> wanted = lines.stream()
                .collect(Collectors.toMap(Line::productId, Line::quantity, Integer::sum, TreeMap::new));

        // Rows are locked in id order. Two orders for the same products then queue up instead of deadlocking.
        Map<UUID, Level> levels = jdbc.sql("""
                        SELECT product_id, on_hand, reserved FROM stock
                        WHERE product_id IN (:ids) ORDER BY product_id FOR UPDATE
                        """)
                .param("ids", wanted.keySet()).query(Level.class).list().stream()
                .collect(Collectors.toMap(Level::productId, level -> level));

        List<UUID> unavailable = wanted.entrySet().stream()
                .filter(line -> !levels.containsKey(line.getKey())
                        || levels.get(line.getKey()).available() < line.getValue())
                .map(Map.Entry::getKey)
                .toList();
        if (!unavailable.isEmpty()) {
            return unavailable;
        }

        jdbc.sql("INSERT INTO reservations (order_id, status) VALUES (:orderId, 'HELD')")
                .param("orderId", orderId).update();
        wanted.forEach((productId, quantity) -> {
            jdbc.sql("""
                            UPDATE stock SET reserved = reserved + :quantity, updated_at = now()
                            WHERE product_id = :productId
                            """)
                    .param("quantity", quantity).param("productId", productId).update();
            jdbc.sql("""
                            INSERT INTO reservation_lines (order_id, product_id, quantity)
                            VALUES (:orderId, :productId, :quantity)
                            """)
                    .param("orderId", orderId).param("productId", productId).param("quantity", quantity).update();
        });
        return List.of();
    }

    /** The order was paid: the units leave the shelf. */
    @Transactional
    public void commit(UUID orderId) {
        if (close(orderId, "COMMITTED")) {
            settle(orderId, 1);
        }
    }

    /** The order fell through: the units go back on sale. */
    @Transactional
    public void release(UUID orderId) {
        if (close(orderId, "RELEASED")) {
            settle(orderId, 0);
        }
    }

    // Only the first commit or release finds the reservation HELD, so stock moves once.
    private boolean close(UUID orderId, String status) {
        return jdbc.sql("""
                        UPDATE reservations SET status = :status, updated_at = now()
                        WHERE order_id = :orderId AND status = 'HELD'
                        """)
                .param("status", status).param("orderId", orderId).update() == 1;
    }

    private void settle(UUID orderId, int soldFactor) {
        jdbc.sql("SELECT product_id FROM stock WHERE product_id IN "
                        + "(SELECT product_id FROM reservation_lines WHERE order_id = :orderId) "
                        + "ORDER BY product_id FOR UPDATE")
                .param("orderId", orderId).query(UUID.class).list();
        jdbc.sql("""
                        UPDATE stock s
                        SET reserved = s.reserved - l.quantity,
                            on_hand = s.on_hand - l.quantity * :soldFactor,
                            updated_at = now()
                        FROM reservation_lines l
                        WHERE l.order_id = :orderId AND l.product_id = s.product_id
                        """)
                .param("soldFactor", soldFactor).param("orderId", orderId).update();
    }

    public List<Level> levels(Collection<UUID> productIds) {
        if (productIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT product_id, on_hand, reserved FROM stock WHERE product_id IN (:ids)")
                .param("ids", productIds).query(Level.class).list();
    }

    @Transactional
    public Level setOnHand(UUID productId, int onHand) {
        return jdbc.sql("""
                        INSERT INTO stock (product_id, on_hand) VALUES (:productId, :onHand)
                        ON CONFLICT (product_id) DO UPDATE SET on_hand = :onHand, updated_at = now()
                        WHERE stock.reserved <= :onHand
                        RETURNING product_id, on_hand, reserved
                        """)
                .param("productId", productId).param("onHand", onHand).query(Level.class).optional()
                .orElseThrow(() -> ApiException.conflict("stock_reserved",
                        "Open orders are holding more units than that"));
    }
}
