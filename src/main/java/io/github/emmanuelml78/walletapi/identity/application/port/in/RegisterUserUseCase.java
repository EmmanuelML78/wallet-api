package io.github.emmanuelml78.walletapi.identity.application.port.in;

import io.github.emmanuelml78.walletapi.identity.domain.User;

public interface RegisterUserUseCase {

    User register(RegisterUserCommand command);

    record RegisterUserCommand(String email, String password) {

        @Override
        public String toString() {
            return "RegisterUserCommand[email=" + email + ", password=***]";
        }
    }
}
