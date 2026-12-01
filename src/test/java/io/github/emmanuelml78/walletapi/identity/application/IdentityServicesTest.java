package io.github.emmanuelml78.walletapi.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.emmanuelml78.walletapi.identity.application.port.in.IssueTokenUseCase.IssueTokenCommand;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import io.github.emmanuelml78.walletapi.identity.application.port.out.PasswordHasher;
import io.github.emmanuelml78.walletapi.identity.application.port.out.TokenIssuer;
import io.github.emmanuelml78.walletapi.identity.application.port.out.TokenIssuer.AccessToken;
import io.github.emmanuelml78.walletapi.identity.application.port.out.UserRepository;
import io.github.emmanuelml78.walletapi.identity.application.service.IssueTokenService;
import io.github.emmanuelml78.walletapi.identity.application.service.RegisterUserService;
import io.github.emmanuelml78.walletapi.identity.domain.Email;
import io.github.emmanuelml78.walletapi.identity.domain.EmailAlreadyRegisteredException;
import io.github.emmanuelml78.walletapi.identity.domain.InvalidCredentialsException;
import io.github.emmanuelml78.walletapi.identity.domain.User;
import io.github.emmanuelml78.walletapi.identity.domain.WeakPasswordException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class IdentityServicesTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final InMemoryUsers users = new InMemoryUsers();
    private final PasswordHasher hasher = new PasswordHasher() {
        @Override
        public String hash(String raw) {
            return "hashed:" + raw;
        }

        @Override
        public boolean matches(String raw, String hash) {
            return hash.equals("hashed:" + raw);
        }
    };
    private final TokenIssuer tokens = user -> new AccessToken("token-for-" + user.id(), NOW.plusSeconds(3600));

    private final RegisterUserService register = new RegisterUserService(users, hasher, Clock.fixed(NOW, ZoneOffset.UTC));
    private final IssueTokenService issueToken = new IssueTokenService(users, hasher, tokens);

    @Test
    void registersAUserWithAHashedPassword() {
        User user = register.register(new RegisterUserCommand("Ana@Example.com", "s3cretpass"));

        assertThat(user.email().value()).isEqualTo("ana@example.com");
        assertThat(user.passwordHash()).isEqualTo("hashed:s3cretpass");
    }

    @Test
    void emailsAreUniqueIgnoringCase() {
        register.register(new RegisterUserCommand("ana@example.com", "s3cretpass"));

        assertThatThrownBy(() -> register.register(new RegisterUserCommand("ANA@example.com", "0therpass")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void rejectsWeakPasswords() {
        assertThatThrownBy(() -> register.register(new RegisterUserCommand("ana@example.com", "password")))
                .isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void issuesATokenForValidCredentials() {
        User user = register.register(new RegisterUserCommand("ana@example.com", "s3cretpass"));

        AccessToken token = issueToken.issue(new IssueTokenCommand("ana@example.com", "s3cretpass"));

        assertThat(token.value()).isEqualTo("token-for-" + user.id());
    }

    @Test
    void wrongPasswordAndUnknownEmailFailTheSameWay() {
        register.register(new RegisterUserCommand("ana@example.com", "s3cretpass"));

        assertThatThrownBy(() -> issueToken.issue(new IssueTokenCommand("ana@example.com", "wrong-pass1")))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> issueToken.issue(new IssueTokenCommand("nobody@example.com", "s3cretpass")))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> issueToken.issue(new IssueTokenCommand("not-an-email", "s3cretpass")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    private static final class InMemoryUsers implements UserRepository {

        private final Map<Email, User> byEmail = new HashMap<>();

        @Override
        public Optional<User> findByEmail(Email email) {
            return Optional.ofNullable(byEmail.get(email));
        }

        @Override
        public void add(User user) {
            byEmail.put(user.email(), user);
        }
    }
}
