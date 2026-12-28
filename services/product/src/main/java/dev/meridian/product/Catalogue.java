package dev.meridian.product;

import dev.meridian.common.web.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
class Catalogue {

    private final ProductRepository products;

    Catalogue(ProductRepository products) {
        this.products = products;
    }

    @Cacheable(CacheConfig.LISTS)
    public ProductPage search(ProductQuery query) {
        return products.find(query, false);
    }

    public ProductPage searchAll(ProductQuery query) {
        return products.find(query, true);
    }

    @Cacheable(CacheConfig.PRODUCTS)
    public Product bySlug(String slug) {
        return products.findBySlug(slug).orElseThrow(() -> ApiException.notFound("Product"));
    }

    /** Never cached: checkout prices orders from this. */
    public List<Product> byIds(List<UUID> ids) {
        return products.findByIds(ids);
    }

    public List<Category> categories() {
        return products.categories();
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = CacheConfig.LISTS, allEntries = true),
            @CacheEvict(cacheNames = CacheConfig.PRODUCTS, allEntries = true)
    })
    public Product save(Product product, boolean isNew) {
        try {
            if (isNew) {
                products.insert(product);
            } else if (!products.update(product)) {
                throw ApiException.notFound("Product");
            }
            return product;
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("slug_taken", "Another product already uses this address");
        } catch (DataIntegrityViolationException e) {
            throw ApiException.unprocessable("unknown_category", "That category does not exist");
        }
    }
}
