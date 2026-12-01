package io.github.emmanuelml78.walletapi.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdentityDomainTest {

    @Test
    void emailIsNormalizedToLowerCase() {
        assertThat(new Email("  Ana.Gomez@Example.COM ").value()).isEqualTo("ana.gomez@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "no-at-sign", "two@@example.com", "missing@tld", "spa ce@example.com"})
    void rejectsMalformedEmails(String value) {
        assertThatThrownBy(() -> new Email(value)).isInstanceOf(InvalidEmailException.class);
    }

    @Test
    void acceptsAPasswordWithLettersAndDigits() {
        assertThatCode(() -> PasswordPolicy.check("s3cretpass")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"short1", "onlyletters", "1234567890"})
    void rejectsWeakPasswords(String value) {
        assertThatThrownBy(() -> PasswordPolicy.check(value)).isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void rejectsPasswordsLongerThanTheBcryptLimit() {
        assertThatThrownBy(() -> PasswordPolicy.check("a1".repeat(37))).isInstanceOf(WeakPasswordException.class);
    }
}
