package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface LedgerEntryJpaRepository extends JpaRepository<LedgerEntryJpaEntity, UUID> {

    Page<LedgerEntryJpaEntity> findByWalletId(UUID walletId, Pageable pageable);
}
