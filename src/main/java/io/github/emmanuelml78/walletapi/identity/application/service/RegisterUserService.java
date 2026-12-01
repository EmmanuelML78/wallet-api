package io.github.emmanuelml78.walletapi.identity.application.service;

import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.out.PasswordHasher;
import io.github.emmanuelml78.walletapi.identity.application.port.out.UserRepository;
import io.github.emmanuelml78.walletapi.identity.domain.Email;
import io.github.emmanuelml78.walletapi.identity.domain.EmailAlreadyRegisteredException;
import io.github.emmanuelml78.walletapi.identity.domain.PasswordPolicy;
import io.github.emmanuelml78.walletapi.identity.domain.User;
import java.time.Clock;

public class RegisterUserService implements RegisterUserUseCase {

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final Clock clock;

    public RegisterUserService(UserRepository users, PasswordHasher hasher, Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.clock = clock;
    }

    @Override
    public User register(RegisterUserCommand command) {
        Email email = new Email(command.email());
        PasswordPolicy.check(command.password());
        if (users.findByEmail(email).isPresent()) {
            throw new EmailAlreadyRegisteredException();
        }
        User user = User.register(email, hasher.hash(command.password()), clock.instant());
        users.add(user);
        return user;
    }
}
