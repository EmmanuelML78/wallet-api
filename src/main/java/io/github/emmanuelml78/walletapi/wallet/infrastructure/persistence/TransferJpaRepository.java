package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface TransferJpaRepository extends JpaRepository<TransferJpaEntity, UUID> {

    Optional<TransferJpaEntity> findBySourceWalletIdAndIdempotencyKey(UUID sourceWalletId, String idempotencyKey);
}
