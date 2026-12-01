package io.github.emmanuelml78.walletapi.identity.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.identity.domain.Email;
import io.github.emmanuelml78.walletapi.identity.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Persistence model for {@link User}; kept separate so the domain has no JPA annotations. */
@Entity
@Table(name = "users")
class UserJpaEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected UserJpaEntity() {
        // for JPA
    }

    static UserJpaEntity from(User user) {
        UserJpaEntity entity = new UserJpaEntity();
        entity.id = user.id();
        entity.email = user.email().value();
        entity.passwordHash = user.passwordHash();
        entity.createdAt = user.createdAt();
        return entity;
    }

    User toDomain() {
        return new User(id, new Email(email), passwordHash, createdAt);
    }
}
