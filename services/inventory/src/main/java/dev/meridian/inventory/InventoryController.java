package dev.meridian.inventory;

import dev.meridian.inventory.StockService.Level;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inventory")
class InventoryController {

    record Availability(UUID productId, int available) {
    }

    record StockUpdate(@PositiveOrZero @Max(1_000_000) int onHand) {
    }

    private final StockService stock;

    InventoryController(StockService stock) {
        this.stock = stock;
    }

    @GetMapping
    List<Availability> availability(@RequestParam @Size(max = 100) List<UUID> ids) {
        return stock.levels(ids).stream()
                .map(level -> new Availability(level.productId(), level.available()))
                .toList();
    }

    @GetMapping("/levels")
    @PreAuthorize("hasRole('ADMIN')")
    List<Level> levels(@RequestParam @Size(max = 100) List<UUID> ids) {
        return stock.levels(ids);
    }

    @PutMapping("/{productId}")
    @PreAuthorize("hasRole('ADMIN')")
    Level update(@PathVariable UUID productId, @Valid @RequestBody StockUpdate request) {
        return stock.setOnHand(productId, request.onHand());
    }
}
