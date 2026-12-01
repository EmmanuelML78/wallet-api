package io.github.emmanuelml78.walletapi.identity.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.identity.application.port.out.UserRepository;
import io.github.emmanuelml78.walletapi.identity.domain.Email;
import io.github.emmanuelml78.walletapi.identity.domain.User;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class UserPersistenceAdapter implements UserRepository {

    private final UserJpaRepository jpa;
    private final EntityManager entityManager;

    UserPersistenceAdapter(UserJpaRepository jpa, EntityManager entityManager) {
        this.jpa = jpa;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<User> findByEmail(Email email) {
        return jpa.findByEmail(email.value()).map(UserJpaEntity::toDomain);
    }

    @Override
    public void add(User user) {
        entityManager.persist(UserJpaEntity.from(user));
    }
}
