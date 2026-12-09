package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.eventbridge.EventBridgeOutboxPublisher;
import io.micrometer.observation.ObservationPredicate;
import java.net.URI;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.EventBridgeClientBuilder;

/**
 * Wires the relay that drains the outbox into Amazon EventBridge.
 *
 * <p>Off by default, so the API runs with nothing but PostgreSQL. Events are still
 * written to the outbox while the relay is off; they are published once it is
 * turned on.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "wallet.outbox.relay.enabled", havingValue = "true")
@EnableScheduling
@EnableConfigurationProperties(OutboxProperties.class)
class OutboxRelayConfiguration {

    @Bean
    EventBridgeClient outboxEventBridgeClient(OutboxProperties properties) {
        OutboxProperties.EventBridge settings = properties.eventbridge();
        EventBridgeClientBuilder builder = EventBridgeClient.builder();
        if (settings.region() != null && !settings.region().isBlank()) {
            builder.region(Region.of(settings.region()));
        }
        if (settings.endpoint() != null && !settings.endpoint().isBlank()) {
            builder.endpointOverride(URI.create(settings.endpoint()));
        }
        return builder.build();
    }

    @Bean
    OutboxPublisher outboxPublisher(EventBridgeClient client, OutboxProperties properties) {
        return new EventBridgeOutboxPublisher(client, properties.eventbridge().busName(),
                properties.eventbridge().source());
    }

    @Bean
    OutboxRelay outboxRelay(OutboxEventJpaRepository repository, PlatformTransactionManager transactionManager,
                            OutboxPublisher publisher, Clock clock, OutboxProperties properties) {
        return new OutboxRelay(repository, new TransactionTemplate(transactionManager), publisher, clock,
                properties.relay().batchSize());
    }

    /**
     * The relay runs every second; a trace per run would bury the traces of real
     * requests. The events it publishes already carry the trace that recorded them.
     */
    @Bean
    ObservationPredicate skipOutboxRelayRuns() {
        return (name, context) -> !(context instanceof ScheduledTaskObservationContext task
                && OutboxRelay.class.isAssignableFrom(task.getTargetClass()));
    }
}
