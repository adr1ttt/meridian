package dev.meridian.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** No service is running here, so 503 means the gateway let the request through. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "AUTH_URL=http://localhost:1", "PRODUCT_URL=http://localhost:1", "CART_URL=http://localhost:1",
        "INVENTORY_URL=http://localhost:1", "ORDER_URL=http://localhost:1"
})
class GatewaySecurityTest {

    @LocalServerPort
    int port;

    @ParameterizedTest
    @CsvSource({
            "GET,    /api/products,         503",
            "GET,    /api/inventory?ids=1,  503",
            "GET,    /api/cart,             503",
            "POST,   /api/auth/login,       503",
            "POST,   /api/products,         401",
            "PUT,    /api/inventory/1,      401",
            "GET,    /api/orders,           401",
            "POST,   /api/payments/1,       401",
            "GET,    /api/auth/me,          401"
    })
    void guestsReachOnlyWhatIsPublic(String method, String path, int status) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .method(method, HttpRequest.BodyPublishers.noBody()).build();
            assertThat(client.send(request, BodyHandlers.ofString()).statusCode()).isEqualTo(status);
        }
    }
}
