package io.github.emmanuelml78.walletapi.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.RSAKey;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtSigningKeysTest {

    @Test
    void loadsAPkcs8PemPrivateKey() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        RSAKey key = JwtSigningKeys.load(properties(pem(pair.getPrivate()), false));

        assertThat(key.toRSAPublicKey()).isEqualTo(pair.getPublic());
        assertThat(key.isPrivate()).isTrue();
        assertThat(key.getKeyID()).isEqualTo(key.computeThumbprint().toString());
    }

    @Test
    void rejectsKeysShorterThan2048Bits() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        String pem = pem(generator.generateKeyPair().getPrivate());

        assertThatThrownBy(() -> JwtSigningKeys.load(properties(pem, false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("2048 bits");
    }

    @Test
    void generatesAKeyOnlyWhenAskedTo() {
        assertThat(JwtSigningKeys.load(properties("", true)).isPrivate()).isTrue();
        assertThatThrownBy(() -> JwtSigningKeys.load(properties("", false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_PRIVATE_KEY");
    }

    @Test
    void rejectsSomethingThatIsNotAPrivateKey() {
        assertThatThrownBy(() -> JwtSigningKeys.load(properties("not a key", false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PKCS#8");
    }

    private static String pem(PrivateKey key) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(key.getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
    }

    private static JwtProperties properties(String privateKey, boolean generateKey) {
        return new JwtProperties(privateKey, generateKey, "wallet-api", Duration.ofHours(1));
    }
}
