package dev.meridian.product;

import java.util.UUID;

public record Product(UUID id, String slug, String name, String category, String summary, String description,
                      String material, String dimensions, long priceCents, String image, boolean featured,
                      boolean active) {
}
