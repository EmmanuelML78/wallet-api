package io.github.emmanuelml78.walletapi.identity.application.port.in;

import io.github.emmanuelml78.walletapi.identity.application.port.out.TokenIssuer.AccessToken;

/** Exchanges valid credentials for a short-lived access token. */
public interface IssueTokenUseCase {

    AccessToken issue(IssueTokenCommand command);

    record IssueTokenCommand(String email, String password) {

        @Override
        public String toString() {
            return "IssueTokenCommand[email=" + email + ", password=***]";
        }
    }
}
