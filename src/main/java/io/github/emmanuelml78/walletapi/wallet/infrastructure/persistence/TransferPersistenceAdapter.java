package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.application.port.out.TransferRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.Transfer;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class TransferPersistenceAdapter implements TransferRepository {

    private final TransferJpaRepository jpa;
    private final EntityManager entityManager;

    TransferPersistenceAdapter(TransferJpaRepository jpa, EntityManager entityManager) {
        this.jpa = jpa;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<Transfer> findByIdempotencyKey(WalletId sourceWalletId, IdempotencyKey key) {
        return jpa.findBySourceWalletIdAndIdempotencyKey(sourceWalletId.value(), key.value())
                .map(TransferJpaEntity::toDomain);
    }

    @Override
    public void add(Transfer transfer) {
        entityManager.persist(TransferJpaEntity.from(transfer));
    }
}
