package dev.meridian.auth;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import dev.meridian.auth.TokenService.Tokens;
import dev.meridian.common.web.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AuthController {

    record Registration(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String password) {
    }

    record Credentials(@NotBlank String email, @NotBlank String password) {
    }

    record RefreshRequest(@NotBlank String refreshToken) {
    }

    record Profile(UUID id, String email, String name, String role) {
    }

    record Session(Profile user, Tokens tokens) {
    }

    private final UserRepository users;
    private final TokenService tokens;
    private final PasswordEncoder passwords;
    private final RSAKey signingKey;
    private final String dummyHash;

    AuthController(UserRepository users, TokenService tokens, PasswordEncoder passwords, RSAKey signingKey) {
        this.users = users;
        this.tokens = tokens;
        this.passwords = passwords;
        this.signingKey = signingKey;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    Session register(@Valid @RequestBody Registration request) {
        // bcrypt works on 72 bytes at most, and one character can take up to four.
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.unprocessable("password_too_long", "That password is too long, try a shorter one");
        }
        var user = new User(UUID.randomUUID(), request.email().strip(), request.name().strip(),
                passwords.encode(request.password()), "CUSTOMER");
        if (!users.insert(user)) {
            throw ApiException.conflict("email_taken", "An account with this email already exists");
        }
        return session(user);
    }

    @PostMapping("/api/auth/login")
    Session login(@Valid @RequestBody Credentials request) {
        User user = users.findByEmail(request.email().strip()).orElse(null);
        // Hash either way, so response time does not reveal which emails exist.
        boolean matches = passwords.matches(request.password(), user == null ? dummyHash : user.passwordHash());
        if (user == null || !matches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "bad_credentials", "Email or password is incorrect");
        }
        return session(user);
    }

    @PostMapping("/api/auth/refresh")
    Tokens refresh(@Valid @RequestBody RefreshRequest request) {
        return tokens.refresh(request.refreshToken());
    }

    @PostMapping("/api/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest request) {
        tokens.revoke(request.refreshToken());
    }

    @GetMapping("/api/auth/me")
    Profile me(@AuthenticationPrincipal Jwt jwt) {
        return users.findById(UUID.fromString(jwt.getSubject()))
                .map(AuthController::profile)
                .orElseThrow(() -> ApiException.notFound("User"));
    }

    @GetMapping("/.well-known/jwks.json")
    Map<String, Object> jwks() {
        return new JWKSet(signingKey.toPublicJWK()).toJSONObject();
    }

    private Session session(User user) {
        return new Session(profile(user), tokens.issue(user));
    }

    private static Profile profile(User user) {
        return new Profile(user.id(), user.email(), user.name(), user.role());
    }
}
