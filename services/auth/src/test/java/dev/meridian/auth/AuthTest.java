package dev.meridian.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.meridian.common.web.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class AuthTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    MockMvcTester http;

    @Autowired
    TokenService tokens;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcClient jdbc;

    @Test
    void registersOnceAndSignsIn() {
        String body = """
                {"name": "Ada", "email": "Ada@Example.com", "password": "correct horse"}
                """;
        assertThat(post("/api/auth/register", body)).hasStatus(201);
        assertThat(post("/api/auth/register", body.replace("Ada@Example.com", "ada@example.COM"))).hasStatus(409);
        assertThat(post("/api/auth/login", """
                {"email": "ada@example.com", "password": "correct horse"}
                """)).hasStatusOk().bodyJson().extractingPath("$.user.role").isEqualTo("CUSTOMER");
        assertThat(post("/api/auth/login", """
                {"email": "ada@example.com", "password": "wrong horse"}
                """)).hasStatus(401);
    }

    @Test
    void refusesShortPasswords() {
        assertThat(post("/api/auth/register", """
                {"name": "Ada", "email": "short@example.com", "password": "1234567"}
                """)).hasStatus(400).bodyJson().extractingPath("$.fields.password").asString().contains("8 to 72");
    }

    @Test
    void oddInputIsTheClientsFault() {
        assertThat(post("/api/auth/register", """
                {"name": "Ada", "email": "long@example.com", "password": "%s"}
                """.formatted("ж".repeat(40)))).hasStatus(422);
        assertThat(post("/api/auth/login", """
                {"email": "a\\u0000b@example.com", "password": "whatever"}
                """)).hasStatus(400);
    }

    @Test
    void profileNeedsAValidToken() {
        String token = tokens.issue(newUser()).accessToken();

        assertThat(http.get().uri("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).hasStatusOk();
        assertThat(http.get().uri("/api/auth/me")).hasStatus(401);
        assertThat(http.get().uri("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token + "x"))
                .hasStatus(401);
    }

    @Test
    void publishesOnlyThePublicKey() {
        assertThat(http.get().uri("/.well-known/jwks.json")).hasStatusOk()
                .bodyText().contains("\"n\"").doesNotContain("\"d\"");
    }

    @Test
    void replayingAnOldRefreshTokenSignsOutTheWholeFamily() {
        var first = tokens.issue(newUser());
        var second = tokens.refresh(first.refreshToken());
        jdbc.sql("UPDATE refresh_tokens SET used_at = used_at - interval '1 minute' WHERE used_at IS NOT NULL").update();

        assertThatThrownBy(() -> tokens.refresh(first.refreshToken())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tokens.refresh(second.refreshToken())).isInstanceOf(ApiException.class);
    }

    @Test
    void twoTabsCanRefreshAtTheSameMoment() {
        var first = tokens.issue(newUser());

        var tabA = tokens.refresh(first.refreshToken());
        var tabB = tokens.refresh(first.refreshToken());

        assertThat(tokens.refresh(tabA.refreshToken())).isNotNull();
        assertThat(tokens.refresh(tabB.refreshToken())).isNotNull();
    }

    private User newUser() {
        UUID id = UUID.randomUUID();
        var user = new User(id, id + "@example.com", "Ada", "unused", "CUSTOMER");
        users.insert(user);
        return user;
    }

    private MockMvcTester.MockMvcRequestBuilder post(String path, String body) {
        return http.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
