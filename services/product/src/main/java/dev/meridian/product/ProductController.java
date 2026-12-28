package dev.meridian.product;

import dev.meridian.product.ProductQuery.Sort;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProductController {

    record ProductForm(
            @NotBlank @Size(max = 80) @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*",
                    message = "use lowercase letters, numbers and hyphens") String slug,
            @NotBlank @Size(max = 80) String name,
            @NotBlank String category,
            @NotBlank @Size(max = 160) String summary,
            @NotBlank @Size(max = 2000) String description,
            @NotBlank @Size(max = 120) String material,
            @NotBlank @Size(max = 80) String dimensions,
            @Positive long priceCents,
            @NotBlank @Pattern(regexp = "/[\\w./-]+", message = "must be a path such as /products/lamp.webp") String image,
            boolean featured,
            boolean active) {

        Product toProduct(UUID id) {
            return new Product(id, slug, name, category, summary, description, material, dimensions, priceCents,
                    image, featured, active);
        }
    }

    private final Catalogue catalogue;

    ProductController(Catalogue catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping("/api/products")
    ProductPage search(
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(defaultValue = "NEWEST") Sort sort,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(48) int size) {
        return catalogue.search(new ProductQuery(q, category, featured, sort, page, size));
    }

    @GetMapping("/api/products/{slug}")
    Product bySlug(@PathVariable String slug) {
        return catalogue.bySlug(slug);
    }

    @GetMapping("/api/products/batch")
    List<Product> byIds(@RequestParam @Size(max = 100) List<UUID> ids) {
        return catalogue.byIds(ids);
    }

    @GetMapping("/api/categories")
    List<Category> categories() {
        return catalogue.categories();
    }

    @GetMapping("/api/products/all")
    @PreAuthorize("hasRole('ADMIN')")
    ProductPage all(@RequestParam(defaultValue = "0") @Min(0) int page) {
        return catalogue.searchAll(new ProductQuery(null, null, null, Sort.NAME, page, 100));
    }

    @PostMapping("/api/products")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    Product create(@Valid @RequestBody ProductForm form) {
        return catalogue.save(form.toProduct(UUID.randomUUID()), true);
    }

    @PutMapping("/api/products/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    Product update(@PathVariable UUID id, @Valid @RequestBody ProductForm form) {
        return catalogue.save(form.toProduct(id), false);
    }
}
