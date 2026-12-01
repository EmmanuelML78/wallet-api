package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class WalletPersistenceAdapter implements WalletRepository {

    private final WalletJpaRepository jpa;

    WalletPersistenceAdapter(WalletJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Wallet> findById(WalletId id) {
        return jpa.findById(id.value()).map(WalletJpaEntity::toDomain);
    }

    @Override
    public Optional<Wallet> findByOwnerId(UUID ownerId) {
        return jpa.findByOwnerId(ownerId).map(WalletJpaEntity::toDomain);
    }

    /**
     * Within a transaction, {@code findById} returns the entity already loaded by
     * the use case (first-level cache), still carrying the version it was read
     * with. Changing its balance makes Hibernate issue a versioned UPDATE at commit.
     */
    @Override
    public void save(Wallet wallet) {
        jpa.findById(wallet.id().value()).ifPresentOrElse(
                entity -> entity.updateBalance(wallet.balance()),
                () -> jpa.save(WalletJpaEntity.from(wallet)));
    }
}
