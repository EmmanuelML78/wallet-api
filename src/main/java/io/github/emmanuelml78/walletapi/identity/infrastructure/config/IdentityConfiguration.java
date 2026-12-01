package io.github.emmanuelml78.walletapi.identity.infrastructure.config;

import io.github.emmanuelml78.walletapi.identity.application.port.in.IssueTokenUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.out.PasswordHasher;
import io.github.emmanuelml78.walletapi.identity.application.port.out.TokenIssuer;
import io.github.emmanuelml78.walletapi.identity.application.port.out.UserRepository;
import io.github.emmanuelml78.walletapi.identity.application.service.IssueTokenService;
import io.github.emmanuelml78.walletapi.identity.application.service.RegisterUserService;
import io.github.emmanuelml78.walletapi.shared.infrastructure.persistence.TransactionalExecutor;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the plain-Java identity use cases to their adapters. */
@Configuration(proxyBeanMethods = false)
class IdentityConfiguration {

    @Bean
    RegisterUserUseCase registerUserUseCase(UserRepository users, PasswordHasher hasher, Clock clock,
                                            TransactionalExecutor transactions) {
        RegisterUserService service = new RegisterUserService(users, hasher, clock);
        return command -> transactions.execute(() -> service.register(command));
    }

    @Bean
    IssueTokenUseCase issueTokenUseCase(UserRepository users, PasswordHasher hasher, TokenIssuer tokens) {
        return new IssueTokenService(users, hasher, tokens);
    }
}
