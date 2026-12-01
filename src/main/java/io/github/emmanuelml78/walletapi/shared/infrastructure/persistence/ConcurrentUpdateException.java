package io.github.emmanuelml78.walletapi.shared.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

/** The request kept losing races against concurrent requests; the client may retry it. */
public class ConcurrentUpdateException extends DomainException {

    public ConcurrentUpdateException(Throwable cause) {
        super(Category.CONFLICT, "concurrent_update",
                "The resource was modified by a concurrent request, please retry", cause);
    }
}
