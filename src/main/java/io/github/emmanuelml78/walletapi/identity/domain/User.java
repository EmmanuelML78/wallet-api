package io.github.emmanuelml78.walletapi.identity.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A registered user. Only the password hash is ever stored, never the password. */
public record User(UUID id, Email email, String passwordHash, Instant createdAt) {

    public User {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(passwordHash, "passwordHash");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    public static User register(Email email, String passwordHash, Instant now) {
        return new User(UUID.randomUUID(), email, passwordHash, now);
    }
}
