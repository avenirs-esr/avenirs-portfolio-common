package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventMetadataKeys;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventOutboxEntity;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository.StatisticEventOutboxJpaRepository;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class SpringStatisticEventPublisherTest {
  private static final String EPPN = "jane.doe@univ.fr";

  private static final Duration RETRY_DELAY = Duration.ofMinutes(1);

  @Mock private ApplicationEventPublisher applicationEventPublisher;
  @Mock private StatisticEventOutboxJpaRepository outboxRepository;

  private final StatisticActorIdGenerator actorIdGenerator =
      new StatisticActorIdGenerator("secret");
  private SpringStatisticEventPublisher publisher;

  @BeforeEach
  void setup() {
    publisher =
        new SpringStatisticEventPublisher(
            applicationEventPublisher, actorIdGenerator, outboxRepository, RETRY_DELAY);
  }

  private static StatisticEventPayload validPayload() {
    return StatisticEventPayload.of(
        EStatisticEventType.ACTIVITY_PUBLISHED,
        EUserCategory.STAFF,
        "ACTIVITY",
        UUID.randomUUID(),
        Map.of(StatisticEventMetadataKeys.INSTITUTION_ID, UUID.randomUUID().toString()));
  }

  @Nested
  class WhenPublishingAValidEvent {

    @Test
    void thenItShouldPublishTheEventWithThePseudonymizedActorId() {
      BddLogger.given("A valid payload and the eppn of its actor");
      var payload = validPayload();

      BddLogger.when("The event is published");
      publisher.publish(EPPN, payload);

      BddLogger.then("The request carries the pseudonymized actor id and never the eppn");
      var captor = ArgumentCaptor.forClass(StatisticEventPublishedEvent.class);
      verify(applicationEventPublisher).publishEvent(captor.capture());
      assertThat(captor.getValue().eppn()).isEqualTo(EPPN);
      var request = captor.getValue().request();
      assertThat(request.actorId()).isEqualTo(actorIdGenerator.generate(EPPN));
      assertThat(request.toString()).doesNotContain(EPPN);
      assertThat(request.eventId()).isEqualTo(payload.eventId());
      assertThat(request.eventType()).isEqualTo(payload.eventType());
      assertThat(request.actorCategory()).isEqualTo(payload.actorCategory());
      assertThat(request.occurredAt()).isEqualTo(payload.occurredAt());
      assertThat(request.objectType()).isEqualTo(payload.objectType());
      assertThat(request.objectId()).isEqualTo(payload.objectId());
      assertThat(request.metadata()).isEqualTo(payload.metadata());
    }

    @Test
    void thenItShouldStoreTheEventInTheOutboxBeforePublishingIt() {
      BddLogger.given("A valid payload and the eppn of its actor");
      var payload = validPayload();
      var before = Instant.now();

      BddLogger.when("The event is published");
      publisher.publish(EPPN, payload);

      BddLogger.then("The event is stored in the outbox, due for a retry after the retry delay");
      var inOrder = inOrder(outboxRepository, applicationEventPublisher);
      var captor = ArgumentCaptor.forClass(StatisticEventOutboxEntity.class);
      inOrder.verify(outboxRepository).save(captor.capture());
      inOrder
          .verify(applicationEventPublisher)
          .publishEvent(any(StatisticEventPublishedEvent.class));
      var entity = captor.getValue();
      assertThat(entity.getEventId()).isEqualTo(payload.eventId());
      assertThat(entity.getEppn()).isEqualTo(EPPN);
      assertThat(entity.getActorId()).isEqualTo(actorIdGenerator.generate(EPPN));
      assertThat(entity.getEventType()).isEqualTo(payload.eventType());
      assertThat(entity.getMetadata()).isEqualTo(payload.metadata());
      assertThat(entity.getAttempts()).isZero();
      assertThat(entity.getNextAttemptAt()).isAfterOrEqualTo(before.plus(RETRY_DELAY));
    }
  }

  @Nested
  class WhenTheEventCannotBePublished {

    @Test
    void thenAnInvalidPayloadShouldBeIgnored() {
      BddLogger.given("A payload without event type");
      var payload = StatisticEventPayload.of(null, EUserCategory.STUDENT, null, null, null);

      BddLogger.when("The event is published");
      publisher.publish(EPPN, payload);

      BddLogger.then("Nothing is published");
      verify(applicationEventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void thenAMissingEppnShouldNotBeThrownToTheCaller() {
      BddLogger.given("A valid payload without eppn");
      var payload = validPayload();

      BddLogger.when("The event is published");
      BddLogger.then("No exception is thrown and nothing is stored nor published");
      assertThatCode(() -> publisher.publish(null, payload)).doesNotThrowAnyException();
      verify(outboxRepository, never()).save(any());
      verify(applicationEventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void thenAnOutboxFailureShouldNotBeThrownToTheCaller() {
      BddLogger.given("An outbox failing");
      doThrow(new IllegalStateException("boom")).when(outboxRepository).save(any());

      BddLogger.when("The event is published");
      BddLogger.then("No exception is thrown and nothing is published");
      assertThatCode(() -> publisher.publish(EPPN, validPayload())).doesNotThrowAnyException();
      verify(applicationEventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void thenAPublicationFailureShouldNotBeThrownToTheCaller() {
      BddLogger.given("An application event publisher failing");
      doThrow(new IllegalStateException("boom"))
          .when(applicationEventPublisher)
          .publishEvent(any(Object.class));

      BddLogger.when("The event is published");
      BddLogger.then("No exception is thrown");
      assertThatCode(() -> publisher.publish(EPPN, validPayload())).doesNotThrowAnyException();
    }
  }
}
