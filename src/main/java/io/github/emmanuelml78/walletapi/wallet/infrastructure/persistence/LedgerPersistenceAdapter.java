package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.LedgerEntry;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
class LedgerPersistenceAdapter implements LedgerRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final LedgerEntryJpaRepository jpa;
    private final EntityManager entityManager;

    LedgerPersistenceAdapter(LedgerEntryJpaRepository jpa, EntityManager entityManager) {
        this.jpa = jpa;
        this.entityManager = entityManager;
    }

    @Override
    public void append(LedgerEntry entry) {
        entityManager.persist(LedgerEntryJpaEntity.from(entry));
    }

    @Override
    public LedgerPage findByWallet(WalletId walletId, int page, int size) {
        Page<LedgerEntryJpaEntity> result = jpa.findByWalletId(walletId.value(), PageRequest.of(page, size, NEWEST_FIRST));
        return new LedgerPage(
                result.map(LedgerEntryJpaEntity::toDomain).getContent(),
                page,
                size,
                result.getTotalElements());
    }
}
