package dev.meridian.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ProductApiTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static final RequestPostProcessor ADMIN = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    private static final RequestPostProcessor CUSTOMER = jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));

    @Autowired
    MockMvcTester http;

    @Test
    void searchFindsWordsAndHalfTypedNames() {
        assertThat(http.get().uri("/api/products?q=brass lamp")).bodyJson().extractingPath("$.items[*].slug")
                .asArray().contains("dome-lamp", "globe-lamp");
        assertThat(http.get().uri("/api/products?q=glo")).bodyJson().extractingPath("$.items[*].slug")
                .asArray().contains("globe-lamp", "desk-globe");
        assertThat(http.get().uri("/api/products?q=%25")).bodyJson().extractingPath("$.total").isEqualTo(0);
    }

    @Test
    void filtersSortsAndPages() {
        assertThat(http.get().uri("/api/products?category=time&sort=PRICE_ASC&size=2")).bodyJson()
                .extractingPath("$.items[*].slug").asArray().containsExactly("half-hour-glass", "pocket-sundial");
        assertThat(http.get().uri("/api/products?category=time&sort=PRICE_ASC&size=2&page=1")).bodyJson()
                .extractingPath("$.items[*].slug").asArray().containsExactly("arch-desk-clock", "noon-wall-clock");
    }

    @Test
    void cachedPagesShowAPriceChangeRightAway() {
        String mug = "/api/products/tall-mug";
        assertThat(http.get().uri(mug)).bodyJson().extractingPath("$.priceCents").isEqualTo(2200);
        assertThat(http.get().uri(mug)).bodyJson().extractingPath("$.priceCents").isEqualTo(2200);

        assertThat(http.put().uri("/api/products/5e1f0000-0000-4000-8000-000000000013").with(ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content(form("tall-mug", 2500))).hasStatusOk();

        assertThat(http.get().uri(mug)).bodyJson().extractingPath("$.priceCents").isEqualTo(2500);
    }

    @Test
    void onlyAdminsCanAddProducts() {
        assertThat(http.post().uri("/api/products").with(CUSTOMER)
                .contentType(MediaType.APPLICATION_JSON).content(form("tray", 3000))).hasStatus(403);
        assertThat(http.post().uri("/api/products").with(ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content(form("tray", 3000))).hasStatus(201);
        assertThat(http.post().uri("/api/products").with(ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content(form("tray", 3000))).hasStatus(409);
    }

    private static String form(String slug, int priceCents) {
        return """
                {"slug": "%s", "name": "Tall mug", "category": "table", "summary": "A mug.", "description": "A mug.",
                 "material": "Stoneware", "dimensions": "10 cm", "priceCents": %d, "image": "/products/mug.webp",
                 "featured": false, "active": true}
                """.formatted(slug, priceCents);
    }
}
