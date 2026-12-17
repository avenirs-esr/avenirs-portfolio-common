package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.mapper;

import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventOutboxEntity;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import java.time.Instant;

public class StatisticEventOutboxMapper {
  public static final StatisticEventOutboxMapper INSTANCE = new StatisticEventOutboxMapper();

  public StatisticEventOutboxEntity toEntity(
      StatisticEventPublishedEvent event, Instant nextAttemptAt) {
    StatisticEventCreationRequest request = event.request();
    return StatisticEventOutboxEntity.of(
        request.eventId(),
        event.eppn(),
        request.eventType(),
        request.actorId(),
        request.actorCategory(),
        request.occurredAt(),
        request.objectType(),
        request.objectId(),
        request.metadata(),
        0,
        nextAttemptAt);
  }

  public StatisticEventPublishedEvent toPublishedEvent(StatisticEventOutboxEntity entity) {
    return new StatisticEventPublishedEvent(
        entity.getEppn(),
        new StatisticEventCreationRequest(
            entity.getEventId(),
            entity.getEventType(),
            entity.getActorId(),
            entity.getActorCategory(),
            entity.getOccurredAt(),
            entity.getObjectType(),
            entity.getObjectId(),
            entity.getMetadata()));
  }
}
