package dev.meridian.auth;

import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Local accounts with a known password. Off unless DEMO_USERS=true. */
@Component
@ConditionalOnProperty("meridian.auth.demo-users")
class DemoUsers implements ApplicationRunner {

    private static final String PASSWORD = "meridian-demo";

    private final UserRepository users;
    private final PasswordEncoder passwords;

    DemoUsers(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Override
    public void run(ApplicationArguments args) {
        String hash = passwords.encode(PASSWORD);
        users.insert(new User(UUID.randomUUID(), "admin@meridian.test", "Store Admin", hash, "ADMIN"));
        users.insert(new User(UUID.randomUUID(), "customer@meridian.test", "Demo Customer", hash, "CUSTOMER"));
    }
}
