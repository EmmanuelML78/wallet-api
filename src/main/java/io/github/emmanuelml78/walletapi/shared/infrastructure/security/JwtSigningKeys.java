package io.github.emmanuelml78.walletapi.shared.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.converter.RsaKeyConverters;

/**
 * Builds the RSA key that signs tokens. Its key id is the key's RFC 7638
 * thumbprint, so a new key always gets a new id and consumers can tell keys apart
 * during a rotation.
 */
final class JwtSigningKeys {

    private static final Logger log = LoggerFactory.getLogger(JwtSigningKeys.class);
    private static final int MIN_KEY_BITS = 2048;

    private JwtSigningKeys() {
    }

    static RSAKey load(JwtProperties properties) {
        if (properties.privateKey() != null && !properties.privateKey().isBlank()) {
            return fromPem(properties.privateKey());
        }
        if (properties.generateKey()) {
            log.warn("Signing tokens with a generated key: they stop working on restart and other replicas "
                    + "cannot verify them. Use it for local runs only; set JWT_PRIVATE_KEY anywhere else.");
            return generate();
        }
        throw new IllegalStateException("No JWT signing key: set JWT_PRIVATE_KEY to an RSA private key in "
                + "PKCS#8 PEM format (or wallet.security.jwt.generate-key=true for local runs only)");
    }

    private static RSAKey fromPem(String pem) {
        try {
            RSAPrivateKey privateKey = RsaKeyConverters.pkcs8()
                    .convert(new ByteArrayInputStream(pem.getBytes(StandardCharsets.UTF_8)));
            if (!(privateKey instanceof RSAPrivateCrtKey crt)) {
                throw new IllegalStateException("JWT_PRIVATE_KEY must include the CRT parameters");
            }
            if (crt.getModulus().bitLength() < MIN_KEY_BITS) {
                throw new IllegalStateException("JWT_PRIVATE_KEY must be at least " + MIN_KEY_BITS + " bits");
            }
            RSAPublicKey publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
            return signingKey(publicKey, privateKey);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalStateException("JWT_PRIVATE_KEY is not an RSA private key in PKCS#8 PEM format", e);
        }
    }

    private static RSAKey generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(MIN_KEY_BITS);
            KeyPair pair = generator.generateKeyPair();
            return signingKey((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not generate an RSA key", e);
        }
    }

    private static RSAKey signingKey(RSAPublicKey publicKey, RSAPrivateKey privateKey) {
        try {
            return new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyIDFromThumbprint()
                    .build();
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not compute the key id", e);
        }
    }
}
