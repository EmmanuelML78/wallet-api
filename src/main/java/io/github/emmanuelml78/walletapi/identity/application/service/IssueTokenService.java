package io.github.emmanuelml78.walletapi.identity.application.service;

import io.github.emmanuelml78.walletapi.identity.application.port.in.IssueTokenUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.out.PasswordHasher;
import io.github.emmanuelml78.walletapi.identity.application.port.out.TokenIssuer;
import io.github.emmanuelml78.walletapi.identity.application.port.out.TokenIssuer.AccessToken;
import io.github.emmanuelml78.walletapi.identity.application.port.out.UserRepository;
import io.github.emmanuelml78.walletapi.identity.domain.Email;
import io.github.emmanuelml78.walletapi.identity.domain.InvalidCredentialsException;
import io.github.emmanuelml78.walletapi.identity.domain.InvalidEmailException;
import io.github.emmanuelml78.walletapi.identity.domain.User;
import java.util.Optional;

public class IssueTokenService implements IssueTokenUseCase {

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final TokenIssuer tokens;
    /** Hash compared against when the user does not exist, so both paths take similar time. */
    private final String decoyHash;

    public IssueTokenService(UserRepository users, PasswordHasher hasher, TokenIssuer tokens) {
        this.users = users;
        this.hasher = hasher;
        this.tokens = tokens;
        this.decoyHash = hasher.hash("decoy-password-0");
    }

    @Override
    public AccessToken issue(IssueTokenCommand command) {
        Optional<User> user = findUser(command.email());
        String password = command.password() == null ? "" : command.password();
        // Always run the (slow) hash comparison: answering faster for unknown emails
        // would let an attacker discover which emails are registered.
        boolean matches = hasher.matches(password, user.map(User::passwordHash).orElse(decoyHash));
        if (user.isEmpty() || !matches) {
            throw new InvalidCredentialsException();
        }
        return tokens.issueFor(user.get());
    }

    private Optional<User> findUser(String rawEmail) {
        try {
            return users.findByEmail(new Email(rawEmail));
        } catch (InvalidEmailException e) {
            return Optional.empty();
        }
    }
}
