package io.github.emmanuelml78.walletapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositResult;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase.OpenWalletCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferResult;
import io.github.emmanuelml78.walletapi.wallet.domain.InsufficientFundsException;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks the transactional outbox against a real PostgreSQL: every committed
 * money movement leaves exactly one unpublished event row with a stable JSON
 * payload, and a failed operation leaves none.
 */
@AutoConfigureTracing
class OutboxIT extends IntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired RegisterUserUseCase registerUser;
    @Autowired OpenWalletUseCase openWallet;
    @Autowired DepositMoneyUseCase depositMoney;
    @Autowired TransferMoneyUseCase transferMoney;
    @Autowired JdbcTemplate jdbc;
    @Autowired Tracer tracer;

    @Test
    void aDepositStoresAMoneyDepositedEvent() {
        UUID alice = newUser();
        Wallet wallet = openWallet.open(new OpenWalletCommand(alice, "COP"));

        DepositResult result = depositMoney.deposit(new DepositCommand(alice, new BigDecimal("1500.50"), "dep-1"));

        List<Map<String, Object>> rows = outboxRowsFor(wallet.id().value());
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row).containsEntry("event_type", "MoneyDeposited")
                    .containsEntry("aggregate_type", "wallet")
                    .containsEntry("published_at", null);
            JsonNode payload = JSON.readTree(row.get("payload").toString());
            assertThat(payload.get("eventId").asString()).isEqualTo(row.get("id").toString());
            assertThat(payload.get("eventType").asString()).isEqualTo("MoneyDeposited");
            assertThat(payload.get("depositId").asString()).isEqualTo(result.deposit().id().toString());
            assertThat(payload.get("walletId").asString()).isEqualTo(wallet.id().value().toString());
            assertThat(payload.get("ownerId").asString()).isEqualTo(alice.toString());
            assertThat(payload.get("amount").asString()).isEqualTo("1500.50");
            assertThat(payload.get("currency").asString()).isEqualTo("COP");
            assertThat(payload.get("occurredAt").asString()).isNotBlank();
            assertThat(payload.has("traceparent")).as("no trace is active").isFalse();
        });
    }

    @Test
    void anEventRecordedInsideATraceCarriesItsTraceparent() {
        UUID alice = newUser();
        Wallet wallet = openWallet.open(new OpenWalletCommand(alice, "COP"));
        Span request = tracer.nextSpan().name("test request").start();

        try (Tracer.SpanInScope ignored = tracer.withSpan(request)) {
            depositMoney.deposit(new DepositCommand(alice, new BigDecimal("10"), "dep-1"));
        } finally {
            request.end();
        }

        JsonNode payload = JSON.readTree(outboxRowsFor(wallet.id().value()).getFirst().get("payload").toString());
        // W3C trace context: version-traceId-parentSpanId-flags. A consumer continues this trace.
        assertThat(payload.get("traceparent").asString())
                .startsWith("00-" + request.context().traceId() + "-" + request.context().spanId() + "-");
    }

    @Test
    void aTransferStoresAMoneyTransferredEventAndAReplayStoresNothing() {
        UUID alice = newUser();
        UUID bob = newUser();
        Wallet aliceWallet = openWallet.open(new OpenWalletCommand(alice, "COP"));
        Wallet bobWallet = openWallet.open(new OpenWalletCommand(bob, "COP"));
        depositMoney.deposit(new DepositCommand(alice, new BigDecimal("1000"), "dep-1"));
        TransferCommand command = new TransferCommand(alice, bobWallet.id().value(), new BigDecimal("250.5"), "tr-1");

        TransferResult result = transferMoney.transfer(command);
        transferMoney.transfer(command);

        List<Map<String, Object>> transfers = outboxRowsFor(aliceWallet.id().value()).stream()
                .filter(row -> "MoneyTransferred".equals(row.get("event_type")))
                .toList();
        assertThat(transfers).singleElement().satisfies(row -> {
            JsonNode payload = JSON.readTree(row.get("payload").toString());
            assertThat(payload.get("transferId").asString()).isEqualTo(result.transfer().id().toString());
            assertThat(payload.get("sourceWalletId").asString()).isEqualTo(aliceWallet.id().value().toString());
            assertThat(payload.get("targetWalletId").asString()).isEqualTo(bobWallet.id().value().toString());
            assertThat(payload.get("sourceOwnerId").asString()).isEqualTo(alice.toString());
            assertThat(payload.get("targetOwnerId").asString()).isEqualTo(bob.toString());
            assertThat(payload.get("amount").asString()).isEqualTo("250.50");
            assertThat(payload.get("currency").asString()).isEqualTo("COP");
        });
    }

    @Test
    void aFailedTransferLeavesNoEvent() {
        UUID alice = newUser();
        UUID bob = newUser();
        Wallet aliceWallet = openWallet.open(new OpenWalletCommand(alice, "COP"));
        Wallet bobWallet = openWallet.open(new OpenWalletCommand(bob, "COP"));

        assertThatThrownBy(() -> transferMoney.transfer(
                new TransferCommand(alice, bobWallet.id().value(), new BigDecimal("10"), "tr-1")))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(outboxRowsFor(aliceWallet.id().value())).isEmpty();
    }

    private UUID newUser() {
        return registerUser.register(
                new RegisterUserCommand("user-" + UUID.randomUUID() + "@example.com", "s3cretpass")).id();
    }

    private List<Map<String, Object>> outboxRowsFor(UUID walletId) {
        return jdbc.queryForList("""
                SELECT id, aggregate_type, event_type, payload::text AS payload, published_at
                FROM outbox_events
                WHERE aggregate_id = ?
                ORDER BY occurred_at""", walletId);
    }
}
