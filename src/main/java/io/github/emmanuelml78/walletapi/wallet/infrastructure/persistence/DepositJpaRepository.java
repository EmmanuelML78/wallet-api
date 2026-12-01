package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DepositJpaRepository extends JpaRepository<DepositJpaEntity, UUID> {

    Optional<DepositJpaEntity> findByWalletIdAndIdempotencyKey(UUID walletId, String idempotencyKey);
}
