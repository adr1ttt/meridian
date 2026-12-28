package dev.meridian.auth;

import java.util.UUID;

public record User(UUID id, String email, String name, String passwordHash, String role) {
}
