package io.github.emmanuelml78.walletapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

/** End-to-end HTTP tests: real server, real security, real database. */
class WalletApiIT extends IntegrationTest {

    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
    };

    @LocalServerPort
    int port;

    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> {
                    // let each test assert on the status itself
                })
                .build();
    }

    @Test
    void depositAndTransferHappyPath() {
        String alice = registerAndLogin();
        String bob = registerAndLogin();
        openWallet(alice);
        String bobWalletId = (String) openWallet(bob).getBody().get("id");

        ResponseEntity<Map<String, Object>> deposit = post(alice, "/api/wallets/me/deposits", "dep-1", Map.of("amount", 100000));
        assertThat(deposit.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(decimal(deposit.getBody().get("walletBalance"))).isEqualByComparingTo("100000");

        ResponseEntity<Map<String, Object>> transfer = post(alice, "/api/transfers", "tr-1",
                Map.of("targetWalletId", bobWalletId, "amount", "40000.50"));
        assertThat(transfer.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(transfer.getHeaders().getFirst("Idempotent-Replayed")).isEqualTo("false");
        assertThat(decimal(transfer.getBody().get("sourceBalance"))).isEqualByComparingTo("59999.50");

        assertThat(decimal(get(alice, "/api/wallets/me").getBody().get("balance"))).isEqualByComparingTo("59999.50");
        assertThat(decimal(get(bob, "/api/wallets/me").getBody().get("balance"))).isEqualByComparingTo("40000.50");

        Map<String, Object> ledger = get(alice, "/api/wallets/me/ledger?size=10").getBody();
        assertThat(ledger.get("totalElements")).isEqualTo(2);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) ledger.get("items");
        assertThat(items).extracting(item -> item.get("type")).containsExactly("TRANSFER_OUT", "DEPOSIT");
    }

    @Test
    void retriedTransferIsReplayedNotRepeated() {
        String alice = registerAndLogin();
        String bob = registerAndLogin();
        openWallet(alice);
        String bobWalletId = (String) openWallet(bob).getBody().get("id");
        post(alice, "/api/wallets/me/deposits", "dep-1", Map.of("amount", 1000));

        var body = Map.of("targetWalletId", bobWalletId, "amount", 300);
        ResponseEntity<Map<String, Object>> first = post(alice, "/api/transfers", "tr-1", body);
        ResponseEntity<Map<String, Object>> retry = post(alice, "/api/transfers", "tr-1", body);

        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retry.getHeaders().getFirst("Idempotent-Replayed")).isEqualTo("true");
        assertThat(retry.getBody().get("id")).isEqualTo(first.getBody().get("id"));
        assertThat(decimal(get(alice, "/api/wallets/me").getBody().get("balance"))).isEqualByComparingTo("700");

        ResponseEntity<Map<String, Object>> reused = post(alice, "/api/transfers", "tr-1",
                Map.of("targetWalletId", bobWalletId, "amount", 999));
        assertProblem(reused, HttpStatus.CONFLICT, "idempotency_key_reused");
    }

    @Test
    void insufficientFundsIsAProblemDetail() {
        String alice = registerAndLogin();
        String bob = registerAndLogin();
        openWallet(alice);
        String bobWalletId = (String) openWallet(bob).getBody().get("id");

        ResponseEntity<Map<String, Object>> response = post(alice, "/api/transfers", "tr-1",
                Map.of("targetWalletId", bobWalletId, "amount", 1));

        assertProblem(response, HttpStatus.UNPROCESSABLE_CONTENT, "insufficient_funds");
    }

    @Test
    void invalidBodyListsTheFieldErrors() {
        String alice = registerAndLogin();
        openWallet(alice);

        ResponseEntity<Map<String, Object>> response = post(alice, "/api/transfers", "tr-1", Map.of("amount", "-5"));

        assertProblem(response, HttpStatus.BAD_REQUEST, "validation_failed");
        assertThat(response.getBody().get("errors").toString()).contains("targetWalletId", "amount");
    }

    @Test
    void moneyMovementsRequireAnIdempotencyKey() {
        String alice = registerAndLogin();
        openWallet(alice);

        ResponseEntity<Map<String, Object>> response = http.post().uri("/api/wallets/me/deposits")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", 10))
                .retrieve().toEntity(JSON);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void protectedEndpointsRejectMissingOrForgedTokens() {
        ResponseEntity<Map<String, Object>> noToken = http.get().uri("/api/wallets/me").retrieve().toEntity(JSON);
        ResponseEntity<Map<String, Object>> forged = get("not-a-real-token", "/api/wallets/me");

        assertProblem(noToken, HttpStatus.UNAUTHORIZED, "unauthenticated");
        assertThat(noToken.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer");
        assertProblem(forged, HttpStatus.UNAUTHORIZED, "unauthenticated");
    }

    @Test
    void emailCanOnlyBeRegisteredOnceAndBadPasswordsAreRejected() {
        String email = uniqueEmail();
        assertThat(register(email).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        assertProblem(register(email), HttpStatus.CONFLICT, "email_already_registered");

        ResponseEntity<Map<String, Object>> wrongPassword = http.post().uri("/api/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "password", "wrong-pass-1"))
                .retrieve().toEntity(JSON);
        assertProblem(wrongPassword, HttpStatus.UNAUTHORIZED, "invalid_credentials");
    }

    @Test
    void openApiDocumentIsPublic() {
        assertThat(http.get().uri("/v3/api-docs").retrieve().toEntity(String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    // --- helpers -----------------------------------------------------------------------------

    private String registerAndLogin() {
        String email = uniqueEmail();
        register(email);
        ResponseEntity<Map<String, Object>> token = http.post().uri("/api/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "password", "s3cretpass"))
                .retrieve().toEntity(JSON);
        assertThat(token.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (String) token.getBody().get("accessToken");
    }

    private ResponseEntity<Map<String, Object>> register(String email) {
        return http.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "password", "s3cretpass"))
                .retrieve().toEntity(JSON);
    }

    private ResponseEntity<Map<String, Object>> openWallet(String token) {
        ResponseEntity<Map<String, Object>> response = http.post().uri("/api/wallets")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve().toEntity(JSON);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response;
    }

    private ResponseEntity<Map<String, Object>> post(String token, String path, String idempotencyKey, Object body) {
        return http.post().uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve().toEntity(JSON);
    }

    private ResponseEntity<Map<String, Object>> get(String token, String path) {
        return http.get().uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve().toEntity(JSON);
    }

    private static void assertProblem(ResponseEntity<Map<String, Object>> response, HttpStatus status, String code) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getHeaders().getContentType()).isNotNull()
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON), "is application/problem+json");
        assertThat(response.getBody()).containsEntry("status", status.value()).containsEntry("code", code);
    }

    private static BigDecimal decimal(Object value) {
        return new BigDecimal(String.valueOf(value));
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }
}
