package io.github.emmanuelml78.walletapi;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase.OpenWalletCommand;
import io.micrometer.registry.otlp.OtlpMeterRegistry;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

/**
 * Prometheus metrics: the outbox backlog is visible, and only on the management
 * port, which is never exposed to clients.
 */
@AutoConfigureMetrics
class MetricsIT extends IntegrationTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired RegisterUserUseCase registerUser;
    @Autowired OpenWalletUseCase openWallet;
    @Autowired DepositMoneyUseCase depositMoney;
    @Autowired ApplicationContext context;

    @LocalServerPort int port;
    @LocalManagementPort int managementPort;

    @Test
    void exposesTheOutboxBacklogToPrometheus() throws Exception {
        // The relay is off in tests, so this event stays pending.
        UUID owner = registerUser.register(
                new RegisterUserCommand("user-" + UUID.randomUUID() + "@example.com", "s3cretpass")).id();
        openWallet.open(new OpenWalletCommand(owner, "COP"));
        depositMoney.deposit(new DepositCommand(owner, new BigDecimal("10"), "dep-1"));

        HttpResponse<String> scrape = get(managementPort, "/actuator/prometheus");

        assertThat(scrape.statusCode()).isEqualTo(200);
        assertThat(sample(scrape.body(), "wallet_outbox_pending")).isGreaterThanOrEqualTo(1);
        assertThat(sample(scrape.body(), "wallet_outbox_oldest_pending_age_seconds")).isGreaterThanOrEqualTo(0);
    }

    @Test
    void metricsAreNotServedOnThePublicPort() throws Exception {
        assertThat(get(port, "/actuator/prometheus").statusCode()).isNotEqualTo(200);
    }

    @Test
    void doesNotPushMetricsOverOtlp() {
        // The OpenTelemetry starter brings an OTLP metrics registry; Prometheus pulls instead.
        assertThat(context.getBeanNamesForType(OtlpMeterRegistry.class)).isEmpty();
    }

    private static HttpResponse<String> get(int port, String path) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** The value of an untagged sample in the Prometheus text format. */
    private static double sample(String body, String name) {
        Matcher matcher = Pattern.compile("(?m)^" + name + "(?:\\{[^}]*})? (\\S+)$").matcher(body);
        assertThat(matcher.find()).as("metric %s in scrape", name).isTrue();
        return Double.parseDouble(matcher.group(1));
    }
}
