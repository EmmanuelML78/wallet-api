package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.application.port.out.DepositRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.Deposit;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class DepositPersistenceAdapter implements DepositRepository {

    private final DepositJpaRepository jpa;
    private final EntityManager entityManager;

    DepositPersistenceAdapter(DepositJpaRepository jpa, EntityManager entityManager) {
        this.jpa = jpa;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<Deposit> findByIdempotencyKey(WalletId walletId, IdempotencyKey key) {
        return jpa.findByWalletIdAndIdempotencyKey(walletId.value(), key.value()).map(DepositJpaEntity::toDomain);
    }

    @Override
    public void add(Deposit deposit) {
        // persist (not save/merge): the id is assigned by the domain, so this is always an INSERT.
        entityManager.persist(DepositJpaEntity.from(deposit));
    }
}
