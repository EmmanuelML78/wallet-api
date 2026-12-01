package io.github.emmanuelml78.walletapi.wallet.application;

import io.github.emmanuelml78.walletapi.wallet.application.port.out.DepositRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.TransferRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletEventOutbox;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.Deposit;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.LedgerEntry;
import io.github.emmanuelml78.walletapi.wallet.domain.Transfer;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletEvent;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * In-memory implementations of the wallet output ports, used to test the use
 * cases without Spring or a database.
 *
 * <p>Wallets are stored as copies, like a database would: a use case that
 * mutates a loaded wallet but fails before {@code save} leaves storage untouched.
 */
public final class InMemoryWalletAdapters {

    public final Wallets wallets = new Wallets();
    public final Deposits deposits = new Deposits();
    public final Transfers transfers = new Transfers();
    public final Ledger ledger = new Ledger();
    public final Events events = new Events();

    public static final class Wallets implements WalletRepository {

        private final Map<WalletId, Wallet> byId = new HashMap<>();

        @Override
        public Optional<Wallet> findById(WalletId id) {
            return Optional.ofNullable(byId.get(id)).map(Wallets::copy);
        }

        @Override
        public Optional<Wallet> findByOwnerId(UUID ownerId) {
            return byId.values().stream().filter(w -> w.ownerId().equals(ownerId)).findFirst().map(Wallets::copy);
        }

        @Override
        public void save(Wallet wallet) {
            byId.put(wallet.id(), copy(wallet));
        }

        public Wallet get(WalletId id) {
            return findById(id).orElseThrow();
        }

        private static Wallet copy(Wallet w) {
            return Wallet.restore(w.id(), w.ownerId(), w.balance(), w.createdAt());
        }
    }

    public static final class Deposits implements DepositRepository {

        public final List<Deposit> all = new ArrayList<>();

        @Override
        public Optional<Deposit> findByIdempotencyKey(WalletId walletId, IdempotencyKey key) {
            return all.stream()
                    .filter(d -> d.walletId().equals(walletId) && d.idempotencyKey().equals(key))
                    .findFirst();
        }

        @Override
        public void add(Deposit deposit) {
            all.add(deposit);
        }
    }

    public static final class Transfers implements TransferRepository {

        public final List<Transfer> all = new ArrayList<>();

        @Override
        public Optional<Transfer> findByIdempotencyKey(WalletId sourceWalletId, IdempotencyKey key) {
            return all.stream()
                    .filter(t -> t.sourceWalletId().equals(sourceWalletId) && t.idempotencyKey().equals(key))
                    .findFirst();
        }

        @Override
        public void add(Transfer transfer) {
            all.add(transfer);
        }
    }

    public static final class Ledger implements LedgerRepository {

        public final List<LedgerEntry> all = new ArrayList<>();

        @Override
        public void append(LedgerEntry entry) {
            all.add(entry);
        }

        @Override
        public LedgerPage findByWallet(WalletId walletId, int page, int size) {
            List<LedgerEntry> entries = all.stream()
                    .filter(e -> e.walletId().equals(walletId))
                    .sorted(Comparator.comparing(LedgerEntry::createdAt).reversed())
                    .toList();
            List<LedgerEntry> slice = entries.stream().skip((long) page * size).limit(size).toList();
            return new LedgerPage(slice, page, size, entries.size());
        }
    }

    public static final class Events implements WalletEventOutbox {

        public final List<WalletEvent> all = new ArrayList<>();

        @Override
        public void add(WalletEvent event) {
            all.add(event);
        }
    }
}
