package io.github.emmanuelml78.walletapi.identity.application.port.out;

import io.github.emmanuelml78.walletapi.identity.domain.User;
import java.time.Instant;

public interface TokenIssuer {

    AccessToken issueFor(User user);

    record AccessToken(String value, Instant expiresAt) {

        @Override
        public String toString() {
            return "AccessToken[value=***, expiresAt=" + expiresAt + "]";
        }
    }
}
