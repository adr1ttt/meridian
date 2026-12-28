package dev.meridian.product;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ProductRepository {

    private static final String COLUMNS = """
            id, slug, name, category, summary, description, material, dimensions, price_cents, image, featured, active
            """;

    private final JdbcClient jdbc;

    ProductRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    ProductPage find(ProductQuery query, boolean includeInactive) {
        List<String> where = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        where.add("TRUE");
        if (!includeInactive) {
            where.add("active");
        }
        if (query.category() != null) {
            where.add("category = :category");
            params.put("category", query.category());
        }
        if (query.featured() != null) {
            where.add("featured = :featured");
            params.put("featured", query.featured());
        }
        if (query.search() != null && !query.search().isBlank()) {
            // Full text covers whole words, the name match covers half-typed ones.
            where.add("(search @@ websearch_to_tsquery('english', :search) OR name ILIKE :pattern)");
            params.put("search", query.search());
            params.put("pattern", "%" + query.search().strip().replaceAll("([\\\\%_])", "\\\\$1") + "%");
        }
        String filter = " FROM products WHERE " + String.join(" AND ", where);
        long total = jdbc.sql("SELECT count(*)" + filter).params(params).query(Long.class).single();
        List<Product> items = jdbc.sql("SELECT " + COLUMNS + filter
                        + " ORDER BY " + query.sort().sql() + ", id LIMIT :limit OFFSET :offset")
                .params(params)
                .param("limit", query.size())
                .param("offset", (long) query.page() * query.size())
                .query(Product.class).list();
        return new ProductPage(items, query.page(), query.size(), total);
    }

    Optional<Product> findBySlug(String slug) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM products WHERE slug = :slug AND active")
                .param("slug", slug).query(Product.class).optional();
    }

    List<Product> findByIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT " + COLUMNS + " FROM products WHERE id IN (:ids)")
                .param("ids", ids).query(Product.class).list();
    }

    List<Category> categories() {
        return jdbc.sql("""
                        SELECT c.slug, c.name, count(p.id) AS products
                        FROM categories c LEFT JOIN products p ON p.category = c.slug AND p.active
                        GROUP BY c.slug, c.name, c.position ORDER BY c.position
                        """)
                .query(Category.class).list();
    }

    void insert(Product product) {
        jdbc.sql("""
                        INSERT INTO products (id, slug, name, category, summary, description, material, dimensions,
                                              price_cents, image, featured, active)
                        VALUES (:id, :slug, :name, :category, :summary, :description, :material, :dimensions,
                                :priceCents, :image, :featured, :active)
                        """)
                .paramSource(product).update();
    }

    boolean update(Product product) {
        return jdbc.sql("""
                        UPDATE products
                        SET slug = :slug, name = :name, category = :category, summary = :summary,
                            description = :description, material = :material, dimensions = :dimensions,
                            price_cents = :priceCents, image = :image, featured = :featured, active = :active
                        WHERE id = :id
                        """)
                .paramSource(product).update() == 1;
    }
}
