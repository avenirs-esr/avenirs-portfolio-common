package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.mapper.StatisticEventOutboxMapper;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventOutboxEntity;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository.StatisticEventOutboxJpaRepository;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.support.TransactionOperations;

@ExtendWith(MockitoExtension.class)
class StatisticEventOutboxRelayTest {
  private static final String EPPN = "jane.doe@univ.fr";
  private static final Duration RETRY_DELAY = Duration.ofMinutes(1);
  private static final int MAX_ATTEMPTS = 3;
  private static final int BATCH_SIZE = 10;
  private static final Executor SAME_THREAD = Runnable::run;

  @Mock private StatisticEventHttpSender sender;
  @Mock private StatisticEventOutboxJpaRepository outboxRepository;

  private StatisticEventOutboxRelay relay(Executor executor) {
    return new StatisticEventOutboxRelay(
        sender,
        outboxRepository,
        TransactionOperations.withoutTransaction(),
        executor,
        RETRY_DELAY,
        MAX_ATTEMPTS,
        BATCH_SIZE);
  }

  private static StatisticEventPublishedEvent event() {
    return new StatisticEventPublishedEvent(
        EPPN,
        new StatisticEventCreationRequest(
            UUID.randomUUID(),
            EStatisticEventType.TRACE_CREATED,
            "a".repeat(64),
            EUserCategory.STUDENT,
            Instant.parse("2026-11-20T10:00:00Z"),
            "TRACE",
            UUID.randomUUID(),
            Map.of("traceType", "FILE")));
  }

  private static StatisticEventOutboxEntity outboxEntity(int attempts) {
    var entity = StatisticEventOutboxMapper.INSTANCE.toEntity(event(), Instant.now());
    entity.setAttempts(attempts);
    return entity;
  }

  private void dueEvents(StatisticEventOutboxEntity... entities) {
    when(outboxRepository.findDueForUpdate(any(Instant.class), eq(MAX_ATTEMPTS), any(Limit.class)))
        .thenReturn(List.of(entities));
  }

  @Nested
  class WhenAnEventIsPublished {

    @Test
    void thenASentEventShouldBeDeletedFromTheOutbox() {
      BddLogger.given("A statistics service recording the event");
      var event = event();
      when(sender.send(event)).thenReturn(true);

      BddLogger.when("The published event is received");
      relay(SAME_THREAD).onStatisticEventPublished(event);

      BddLogger.then("The event is deleted from the outbox");
      verify(outboxRepository).deleteById(event.request().eventId());
    }

    @Test
    void thenAnEventNotSentShouldBeLeftInTheOutbox() {
      BddLogger.given("A statistics service unavailable");
      var event = event();
      when(sender.send(event)).thenReturn(false);

      BddLogger.when("The published event is received");
      relay(SAME_THREAD).onStatisticEventPublished(event);

      BddLogger.then("The event is left in the outbox for the relay");
      verify(outboxRepository, never()).deleteById(any());
    }

    @Test
    void thenAFullQueueShouldLeaveTheEventInTheOutboxWithoutException() {
      BddLogger.given("An executor rejecting every task");
      Executor rejecting =
          task -> {
            throw new RejectedExecutionException("full");
          };

      BddLogger.when("The published event is received");
      BddLogger.then("No exception is thrown, nothing is sent and the event stays in the outbox");
      assertThatCode(() -> relay(rejecting).onStatisticEventPublished(event()))
          .doesNotThrowAnyException();
      verify(sender, never()).send(any());
      verify(outboxRepository, never()).deleteById(any());
    }

    @Test
    void thenAFailingDeletionShouldNotBeThrown() {
      BddLogger.given("An event recorded by statistics but an outbox failing on deletion");
      var event = event();
      when(sender.send(event)).thenReturn(true);
      doThrow(new IllegalStateException("boom")).when(outboxRepository).deleteById(any());

      BddLogger.when("The published event is received");
      BddLogger.then("No exception is thrown");
      assertThatCode(() -> relay(SAME_THREAD).onStatisticEventPublished(event))
          .doesNotThrowAnyException();
    }
  }

  @Nested
  class WhenTheRelayRuns {

    @Test
    void thenTheDueEventsShouldBeSentAndTheSentOnesDeleted() {
      BddLogger.given("Two due events, the statistics service recording only the first one");
      var recorded = outboxEntity(0);
      var failing = outboxEntity(0);
      dueEvents(recorded, failing);
      when(sender.send(any()))
          .thenAnswer(
              invocation ->
                  invocation
                      .<StatisticEventPublishedEvent>getArgument(0)
                      .request()
                      .eventId()
                      .equals(recorded.getEventId()));

      BddLogger.when("The relay runs");
      var before = Instant.now();
      relay(SAME_THREAD).relayDueEvents();

      BddLogger.then("The recorded event is deleted, the other one is scheduled for a retry");
      verify(outboxRepository).deleteById(recorded.getEventId());
      verify(outboxRepository, never()).deleteById(failing.getEventId());
      assertThat(failing.getAttempts()).isEqualTo(1);
      assertThat(failing.getNextAttemptAt()).isAfterOrEqualTo(before.plus(RETRY_DELAY));
    }

    @Test
    void thenTheEventsShouldBeReadByBatchesUpToTheMaximumAttempts() {
      BddLogger.given("No due event");
      dueEvents();

      BddLogger.when("The relay runs");
      relay(SAME_THREAD).relayDueEvents();

      BddLogger.then("The due events are read by batches, below the maximum attempts");
      verify(outboxRepository)
          .findDueForUpdate(any(Instant.class), eq(MAX_ATTEMPTS), eq(Limit.of(BATCH_SIZE)));
      verify(sender, never()).send(any());
    }

    @Test
    void thenTheLastFailingAttemptShouldLeaveTheEventInTheOutbox() {
      BddLogger.given("An event at its last attempt and a statistics service unavailable");
      var lastAttempt = outboxEntity(MAX_ATTEMPTS - 1);
      dueEvents(lastAttempt);
      when(sender.send(any())).thenReturn(false);

      BddLogger.when("The relay runs");
      relay(SAME_THREAD).relayDueEvents();

      BddLogger.then("The event reaches the maximum attempts and is left in the outbox");
      assertThat(lastAttempt.getAttempts()).isEqualTo(MAX_ATTEMPTS);
      verify(outboxRepository, never()).deleteById(any());
    }

    @Test
    void thenAFailingOutboxShouldNotBeThrown() {
      BddLogger.given("An outbox failing");
      when(outboxRepository.findDueForUpdate(any(Instant.class), anyInt(), any(Limit.class)))
          .thenThrow(new IllegalStateException("boom"));

      BddLogger.when("The relay runs");
      BddLogger.then("No exception is thrown");
      assertThatCode(() -> relay(SAME_THREAD).relayDueEvents()).doesNotThrowAnyException();
    }
  }

  @Nested
  class WhenComputingTheRetryDelay {

    @Test
    void thenItShouldDoubleAtEachAttemptUpToOneHour() {
      BddLogger.given("A retry delay of one minute");
      var relay = relay(SAME_THREAD);

      BddLogger.when("The delay is computed after each attempt");
      BddLogger.then("It doubles at each attempt and never exceeds one hour");
      assertThat(relay.retryDelayAfter(1)).isEqualTo(Duration.ofMinutes(1));
      assertThat(relay.retryDelayAfter(2)).isEqualTo(Duration.ofMinutes(2));
      assertThat(relay.retryDelayAfter(6)).isEqualTo(Duration.ofMinutes(32));
      assertThat(relay.retryDelayAfter(7)).isEqualTo(StatisticEventOutboxRelay.MAX_RETRY_DELAY);
      assertThat(relay.retryDelayAfter(50)).isEqualTo(StatisticEventOutboxRelay.MAX_RETRY_DELAY);
    }
  }
}
