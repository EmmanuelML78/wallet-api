package io.github.emmanuelml78.walletapi.wallet.domain;

import java.util.regex.Pattern;

/**
 * Client-supplied key that makes a money movement safe to retry: the same key
 * always yields the same single operation.
 */
public record IdempotencyKey(String value) {

    private static final Pattern FORMAT = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    public IdempotencyKey {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new InvalidIdempotencyKeyException();
        }
    }
}
