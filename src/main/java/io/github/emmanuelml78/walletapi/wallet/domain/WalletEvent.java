package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Something that happened to a wallet and that other systems may care about.
 *
 * <p>Events are facts in the past tense. Each one has its own id so consumers can
 * discard duplicates: delivery through the outbox is at-least-once.
 */
public sealed interface WalletEvent permits MoneyDeposited, MoneyTransferred {

    UUID eventId();

    /** The wallet the event belongs to; consumers can use it to keep per-wallet ordering. */
    WalletId walletId();

    Instant occurredAt();
}
