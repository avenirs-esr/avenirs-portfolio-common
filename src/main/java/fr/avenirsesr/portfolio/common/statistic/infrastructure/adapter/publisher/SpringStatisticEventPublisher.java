package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Computes the pseudonymized actor id in the calling thread, then hands the event over to {@link
 * StatisticEventHttpSender}, which sends it once the transaction is committed.
 */
@Slf4j
public class SpringStatisticEventPublisher implements StatisticEventPublisher {
  private final ApplicationEventPublisher applicationEventPublisher;
  private final StatisticActorIdGenerator actorIdGenerator;

  public SpringStatisticEventPublisher(
      ApplicationEventPublisher applicationEventPublisher,
      StatisticActorIdGenerator actorIdGenerator) {
    this.applicationEventPublisher = applicationEventPublisher;
    this.actorIdGenerator = actorIdGenerator;
  }

  @Override
  public void publish(String eppn, StatisticEventPayload payload) {
    if (payload == null || !payload.isValid()) {
      log.warn("Invalid statistic event ignored: {}", payload);
      return;
    }
    try {
      applicationEventPublisher.publishEvent(
          new StatisticEventPublishedEvent(
              eppn, StatisticEventCreationRequest.of(actorIdGenerator.generate(eppn), payload)));
    } catch (RuntimeException e) {
      log.warn("Statistic event [{}] not published: {}", payload.eventType(), e.getMessage());
    }
  }
}
