package io.github.emmanuelml78.walletapi;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tokens are signed with an RSA private key, and anyone can verify them with the
 * public key published as a JWKS. That is what activity-service relies on.
 */
class JwksIT extends IntegrationTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort int port;

    @Test
    void publishesOnlyThePublicKeyWithoutAuthentication() throws Exception {
        HttpResponse<String> response = get("/.well-known/jwks.json", null);

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode key = JSON.readTree(response.body()).get("keys").get(0);
        assertThat(key.get("kty").asString()).isEqualTo("RSA");
        assertThat(key.get("alg").asString()).isEqualTo("RS256");
        assertThat(key.get("use").asString()).isEqualTo("sig");
        assertThat(key.get("kid").asString()).isNotBlank();
        // Private parts of an RSA JWK: they must never leave the service.
        assertThat(key.has("d")).isFalse();
        assertThat(key.has("p")).isFalse();
        assertThat(key.has("q")).isFalse();
    }

    @Test
    void issuesRs256TokensThatTheJwksVerifies() throws Exception {
        String token = tokenForNewUser();

        JsonNode header = JSON.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[0]));
        String publishedKid = JSON.readTree(get("/.well-known/jwks.json", null).body())
                .get("keys").get(0).get("kid").asString();
        assertThat(header.get("alg").asString()).isEqualTo("RS256");
        assertThat(header.get("kid").asString()).isEqualTo(publishedKid);

        // What a consumer service does: verify with nothing but the JWKS URL.
        Jwt jwt = NimbusJwtDecoder.withJwkSetUri(url("/.well-known/jwks.json")).build().decode(token);
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("wallet-api");
        assertThat(jwt.getSubject()).isNotBlank();
    }

    @Test
    void rejectsTokensSignedWithASharedSecret() throws Exception {
        String hs256 = new NimbusJwtEncoder(new ImmutableSecret<>(
                "integration-test-secret-0123456789abcdef".getBytes(StandardCharsets.UTF_8)))
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                        JwtClaimsSet.builder().issuer("wallet-api").subject(UUID.randomUUID().toString())
                                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build()))
                .getTokenValue();

        assertThat(get("/api/wallets/me", hs256).statusCode()).isEqualTo(401);
    }

    private String tokenForNewUser() throws Exception {
        String credentials = """
                {"email":"user-%s@example.com","password":"s3cretpass"}""".formatted(UUID.randomUUID());
        post("/api/auth/register", credentials);
        return JSON.readTree(post("/api/auth/token", credentials).body()).get("accessToken").asString();
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url(path)));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url(path)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }
}
