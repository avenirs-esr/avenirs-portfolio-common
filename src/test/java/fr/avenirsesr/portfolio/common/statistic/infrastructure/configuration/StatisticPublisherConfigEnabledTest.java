package fr.avenirsesr.portfolio.common.statistic.infrastructure.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import fr.avenirsesr.portfolio.common.TestApplication;
import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.mapper.StatisticEventOutboxMapper;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.SpringStatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.StatisticEventOutboxRelay;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository.StatisticEventOutboxJpaRepository;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    classes = TestApplication.class,
    properties = {
      "spring.profiles.active=test",
      "avenirs.statistics.enabled=true",
      "avenirs.statistics.events.endpoint=http://localhost:1/statistics/events",
      "avenirs.statistics.api-key=api-key",
      "avenirs.statistics.actor-secret=secret",
      "avenirs.statistics.timeout=200ms",
      "avenirs.statistics.outbox.relay-interval=200ms"
    })
class StatisticPublisherConfigEnabledTest {
  private static final String EPPN = "jane.doe@univ.fr";

  @Autowired private StatisticEventPublisher publisher;
  @Autowired private StatisticEventOutboxJpaRepository outboxRepository;
  @Autowired private StatisticActorIdGenerator actorIdGenerator;
  @Autowired private TransactionTemplate transactionTemplate;
  @MockitoSpyBean private StatisticEventOutboxRelay relay;

  private static StatisticEventPayload payload() {
    return StatisticEventPayload.of(
        EStatisticEventType.USER_LOGGED_IN, EUserCategory.STUDENT, null, null, null);
  }

  @AfterEach
  void cleanOutbox() {
    outboxRepository.deleteAll();
  }

  @Test
  void thenTheSpringPublisherShouldBeUsed() {
    BddLogger.given("The statistics enabled");
    BddLogger.when("The publisher is injected");
    BddLogger.then("It is the Spring publisher");
    assertThat(publisher).isInstanceOf(SpringStatisticEventPublisher.class);
  }

  @Test
  void thenAnEventPublishedInACommittedTransactionShouldBeSentAndKeptUntilRecorded() {
    BddLogger.given("A transaction publishing an event and a statistics service unavailable");
    var payload = payload();

    BddLogger.when("The transaction is committed");
    transactionTemplate.executeWithoutResult(status -> publisher.publish(EPPN, payload));

    BddLogger.then("The event is handed over to the relay and kept in the outbox");
    verify(relay, timeout(2000)).onStatisticEventPublished(any(StatisticEventPublishedEvent.class));
    assertThat(outboxRepository.findById(payload.eventId())).isPresent();
  }

  @Test
  void thenAnEventPublishedInARolledBackTransactionShouldNotBeSentNorStored() {
    BddLogger.given("A transaction publishing an event");

    BddLogger.when("The transaction is rolled back");
    transactionTemplate.executeWithoutResult(
        status -> {
          publisher.publish(EPPN, payload());
          status.setRollbackOnly();
        });

    BddLogger.then("The event is never handed over to the relay nor stored in the outbox");
    verify(relay, after(500).never())
        .onStatisticEventPublished(any(StatisticEventPublishedEvent.class));
    assertThat(outboxRepository.count()).isZero();
  }

  @Test
  void thenAnEventPublishedOutsideOfATransactionShouldBeSent() {
    BddLogger.given("No transaction");

    BddLogger.when("An event is published");
    publisher.publish(EPPN, payload());

    BddLogger.then("The event is handed over to the relay right away");
    verify(relay, timeout(2000)).onStatisticEventPublished(any(StatisticEventPublishedEvent.class));
  }

  @Test
  void thenADueEventShouldBeRetriedByTheScheduledRelay() throws InterruptedException {
    BddLogger.given("An event due in the outbox and a statistics service unavailable");
    var event =
        new StatisticEventPublishedEvent(
            EPPN, StatisticEventCreationRequest.of(actorIdGenerator.generate(EPPN), payload()));
    UUID eventId = event.request().eventId();
    outboxRepository.save(
        StatisticEventOutboxMapper.INSTANCE.toEntity(event, Instant.now().minusSeconds(1)));

    BddLogger.when("The relay runs on schedule");
    BddLogger.then("The attempt is counted and the next one is scheduled later");
    for (int i = 0;
        i < 30 && outboxRepository.findById(eventId).orElseThrow().getAttempts() == 0;
        i++) {
      Thread.sleep(100);
    }
    var retried = outboxRepository.findById(eventId).orElseThrow();
    assertThat(retried.getAttempts()).isPositive();
    assertThat(retried.getNextAttemptAt()).isAfter(Instant.now());
  }
}
