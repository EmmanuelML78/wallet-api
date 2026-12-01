package io.github.emmanuelml78.walletapi.wallet.infrastructure.web;

import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository.LedgerPage;
import io.github.emmanuelml78.walletapi.wallet.domain.Deposit;
import io.github.emmanuelml78.walletapi.wallet.domain.LedgerEntry;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.Transfer;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** HTTP request and response bodies. The domain model is never serialized directly. */
final class WalletDtos {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";

    private WalletDtos() {
    }

    record OpenWalletRequest(@Pattern(regexp = "[A-Za-z]{3}", message = "must be a 3-letter ISO 4217 code") String currency) {
    }

    record DepositRequest(
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    }

    record TransferRequest(
            @NotNull UUID targetWalletId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    }

    record WalletResponse(UUID id, String currency, BigDecimal balance, Instant createdAt) {

        static WalletResponse from(Wallet wallet) {
            return new WalletResponse(wallet.id().value(), wallet.currency().getCurrencyCode(),
                    wallet.balance().amount(), wallet.createdAt());
        }
    }

    record DepositResponse(UUID id, UUID walletId, BigDecimal amount, String currency,
                           BigDecimal walletBalance, Instant createdAt) {

        static DepositResponse from(Deposit deposit, Money walletBalance) {
            return new DepositResponse(deposit.id(), deposit.walletId().value(), deposit.amount().amount(),
                    deposit.amount().currency().getCurrencyCode(), walletBalance.amount(), deposit.createdAt());
        }
    }

    record TransferResponse(UUID id, UUID sourceWalletId, UUID targetWalletId, BigDecimal amount, String currency,
                            BigDecimal sourceBalance, Instant createdAt) {

        static TransferResponse from(Transfer transfer, Money sourceBalance) {
            return new TransferResponse(transfer.id(), transfer.sourceWalletId().value(),
                    transfer.targetWalletId().value(), transfer.amount().amount(),
                    transfer.amount().currency().getCurrencyCode(), sourceBalance.amount(), transfer.createdAt());
        }
    }

    record LedgerEntryResponse(UUID id, String type, BigDecimal amount, BigDecimal balanceAfter,
                               UUID referenceId, Instant createdAt) {

        static LedgerEntryResponse from(LedgerEntry entry) {
            return new LedgerEntryResponse(entry.id(), entry.type().name(), entry.amount().amount(),
                    entry.balanceAfter().amount(), entry.referenceId(), entry.createdAt());
        }
    }

    record LedgerPageResponse(List<LedgerEntryResponse> items, int page, int size, long totalElements, int totalPages) {

        static LedgerPageResponse from(LedgerPage page) {
            return new LedgerPageResponse(page.entries().stream().map(LedgerEntryResponse::from).toList(),
                    page.page(), page.size(), page.totalElements(), page.totalPages());
        }
    }
}
