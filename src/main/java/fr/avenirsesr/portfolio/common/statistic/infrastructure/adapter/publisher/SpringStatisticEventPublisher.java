package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.mapper.StatisticEventOutboxMapper;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository.StatisticEventOutboxJpaRepository;
import java.time.Duration;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Stores the event in the outbox in the transaction of the caller, so that it is kept only if the
 * business action is committed, then hands it over to {@link StatisticEventOutboxRelay}.
 */
@Slf4j
public class SpringStatisticEventPublisher implements StatisticEventPublisher {
  private final ApplicationEventPublisher applicationEventPublisher;
  private final StatisticActorIdGenerator actorIdGenerator;
  private final StatisticEventOutboxJpaRepository outboxRepository;
  private final Duration retryDelay;

  public SpringStatisticEventPublisher(
      ApplicationEventPublisher applicationEventPublisher,
      StatisticActorIdGenerator actorIdGenerator,
      StatisticEventOutboxJpaRepository outboxRepository,
      Duration retryDelay) {
    this.applicationEventPublisher = applicationEventPublisher;
    this.actorIdGenerator = actorIdGenerator;
    this.outboxRepository = outboxRepository;
    this.retryDelay = retryDelay;
  }

  @Override
  public void publish(String eppn, StatisticEventPayload payload) {
    if (payload == null || !payload.isValid()) {
      log.warn("Invalid statistic event ignored: {}", payload);
      return;
    }
    try {
      StatisticEventPublishedEvent event =
          new StatisticEventPublishedEvent(
              eppn, StatisticEventCreationRequest.of(actorIdGenerator.generate(eppn), payload));
      outboxRepository.save(
          StatisticEventOutboxMapper.INSTANCE.toEntity(event, Instant.now().plus(retryDelay)));
      applicationEventPublisher.publishEvent(event);
    } catch (RuntimeException e) {
      log.warn("Statistic event [{}] not published: {}", payload.eventType(), e.getMessage());
    }
  }
}
