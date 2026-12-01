package io.github.emmanuelml78.walletapi.shared.domain;

/**
 * Base type for every business error.
 *
 * <p>The {@link Category} lets inbound adapters (HTTP, messaging...) translate errors
 * without knowing each concrete subtype, and the {@code code} is a stable,
 * machine-readable identifier that clients can rely on.
 */
public abstract class DomainException extends RuntimeException {

    public enum Category {
        INVALID_INPUT,
        NOT_FOUND,
        CONFLICT,
        BUSINESS_RULE,
        UNAUTHENTICATED
    }

    private final Category category;
    private final String code;

    protected DomainException(Category category, String code, String message) {
        this(category, code, message, null);
    }

    protected DomainException(Category category, String code, String message, Throwable cause) {
        super(message, cause);
        this.category = category;
        this.code = code;
    }

    public Category category() {
        return category;
    }

    public String code() {
        return code;
    }
}
