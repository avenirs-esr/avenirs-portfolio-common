package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository;

import static org.assertj.core.api.Assertions.assertThat;

import fr.avenirsesr.portfolio.common.TestApplication;
import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.mapper.StatisticEventOutboxMapper;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventOutboxEntity;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(classes = TestApplication.class, properties = "spring.profiles.active=test")
@Transactional
class StatisticEventOutboxJpaRepositoryTest {
  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);
  private static final int MAX_ATTEMPTS = 3;

  @Autowired private StatisticEventOutboxJpaRepository outboxRepository;

  private StatisticEventOutboxEntity stored(Instant nextAttemptAt, int attempts) {
    var event =
        new StatisticEventPublishedEvent(
            "jane.doe@univ.fr",
            new StatisticEventCreationRequest(
                UUID.randomUUID(),
                EStatisticEventType.FEEDBACK_REQUESTED,
                "a".repeat(64),
                EUserCategory.STUDENT,
                NOW,
                "FEEDBACK",
                UUID.randomUUID(),
                Map.of("institutionId", UUID.randomUUID().toString())));
    var entity = StatisticEventOutboxMapper.INSTANCE.toEntity(event, nextAttemptAt);
    entity.setAttempts(attempts);
    return outboxRepository.saveAndFlush(entity);
  }

  @Test
  void thenOnlyTheDueEventsBelowTheMaximumAttemptsShouldBeFoundOldestFirst() {
    BddLogger.given(
        "Events due, not due yet and at the maximum attempts, with their metadata stored");
    var dueLater = stored(NOW.minusSeconds(10), 1);
    var dueFirst = stored(NOW.minusSeconds(60), 0);
    stored(NOW.plusSeconds(60), 0);
    stored(NOW.minusSeconds(120), MAX_ATTEMPTS);

    BddLogger.when("The due events are searched");
    var due = outboxRepository.findDueForUpdate(NOW, MAX_ATTEMPTS, Limit.of(10));

    BddLogger.then("Only the due events below the maximum attempts are found, oldest first");
    assertThat(due)
        .extracting(StatisticEventOutboxEntity::getEventId)
        .containsExactly(dueFirst.getEventId(), dueLater.getEventId());
    assertThat(due.getFirst().getMetadata()).isEqualTo(dueFirst.getMetadata());
  }

  @Test
  void thenTheDueEventsShouldBeLimitedToTheBatchSize() {
    BddLogger.given("Three due events");
    stored(NOW.minusSeconds(3), 0);
    stored(NOW.minusSeconds(2), 0);
    stored(NOW.minusSeconds(1), 0);

    BddLogger.when("The due events are searched by batches of two");
    var due = outboxRepository.findDueForUpdate(NOW, MAX_ATTEMPTS, Limit.of(2));

    BddLogger.then("Only two events are found");
    assertThat(due).hasSize(2);
  }
}
