package dev.meridian.auth;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {

    private final JdbcClient jdbc;

    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false when the email is already registered. */
    boolean insert(User user) {
        return jdbc.sql("""
                        INSERT INTO users (id, email, name, password_hash, role)
                        VALUES (:id, :email, :name, :passwordHash, :role)
                        ON CONFLICT (lower(email)) DO NOTHING
                        """)
                .paramSource(user).update() == 1;
    }

    Optional<User> findByEmail(String email) {
        return jdbc.sql("SELECT * FROM users WHERE lower(email) = lower(:email)")
                .param("email", email).query(User.class).optional();
    }

    Optional<User> findById(UUID id) {
        return jdbc.sql("SELECT * FROM users WHERE id = :id").param("id", id).query(User.class).optional();
    }
}
