package io.github.emmanuelml78.walletapi.identity.application.port.out;

import io.github.emmanuelml78.walletapi.identity.domain.Email;
import io.github.emmanuelml78.walletapi.identity.domain.User;
import java.util.Optional;

public interface UserRepository {

    Optional<User> findByEmail(Email email);

    /** Must enforce uniqueness of the email. */
    void add(User user);
}
