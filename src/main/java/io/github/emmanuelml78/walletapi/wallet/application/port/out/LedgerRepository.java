package io.github.emmanuelml78.walletapi.wallet.application.port.out;

import io.github.emmanuelml78.walletapi.wallet.domain.LedgerEntry;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import java.util.List;

public interface LedgerRepository {

    void append(LedgerEntry entry);

    /** Newest entries first. */
    LedgerPage findByWallet(WalletId walletId, int page, int size);

    record LedgerPage(List<LedgerEntry> entries, int page, int size, long totalElements) {

        public int totalPages() {
            return size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        }
    }
}
