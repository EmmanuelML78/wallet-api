package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;

class OutboxRelayTracingTest {

    private final ObservationRegistry registry = ObservationRegistry.create();

    OutboxRelayTracingTest() {
        registry.observationConfig()
                .observationHandler(context -> true)
                .observationPredicate(new OutboxRelayConfiguration().skipOutboxRelayRuns());
    }

    @Test
    void relayRunsAreNotTraced() throws NoSuchMethodException {
        var run = new ScheduledTaskObservationContext(mock(OutboxRelay.class),
                OutboxRelay.class.getDeclaredMethod("relayOnSchedule"));

        assertThat(Observation.createNotStarted("tasks.scheduled.execution", () -> run, registry).isNoop()).isTrue();
    }

    @Test
    void otherScheduledTasksAndRequestsStillAre() throws NoSuchMethodException {
        var otherTask = new ScheduledTaskObservationContext(new Object(), Object.class.getMethod("toString"));

        assertThat(Observation.createNotStarted("tasks.scheduled.execution", () -> otherTask, registry).isNoop())
                .isFalse();
        assertThat(Observation.createNotStarted("http.server.requests", registry).isNoop()).isFalse();
    }
}
