package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The eppn is only kept to resolve the scope of the actor when sending. */
@Entity
@Table(
    name = "statistic_event_outbox",
    indexes = {
      @Index(name = "idx_statistic_event_outbox_next_attempt_at", columnList = "next_attempt_at")
    })
@NoArgsConstructor
@Getter
@Setter
public class StatisticEventOutboxEntity {
  @Id
  @Column(name = "event_id")
  private UUID eventId;

  @Column(name = "eppn", nullable = false)
  private String eppn;

  @Enumerated(EnumType.STRING)
  @Column(name = "event_type", nullable = false, length = 64)
  private EStatisticEventType eventType;

  @Column(name = "actor_id", nullable = false, length = StatisticActorIdGenerator.ACTOR_ID_LENGTH)
  private String actorId;

  @Enumerated(EnumType.STRING)
  @Column(name = "actor_category", nullable = false, length = 32)
  private EUserCategory actorCategory;

  @Column(name = "occurred_at", nullable = false)
  private Instant occurredAt;

  @Column(name = "object_type", length = 64)
  private String objectType;

  @Column(name = "object_id")
  private UUID objectId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "metadata")
  private Map<String, Object> metadata;

  @Column(name = "attempts", nullable = false)
  private int attempts;

  @Column(name = "next_attempt_at", nullable = false)
  private Instant nextAttemptAt;

  private StatisticEventOutboxEntity(
      UUID eventId,
      String eppn,
      EStatisticEventType eventType,
      String actorId,
      EUserCategory actorCategory,
      Instant occurredAt,
      String objectType,
      UUID objectId,
      Map<String, Object> metadata,
      int attempts,
      Instant nextAttemptAt) {
    this.eventId = eventId;
    this.eppn = eppn;
    this.eventType = eventType;
    this.actorId = actorId;
    this.actorCategory = actorCategory;
    this.occurredAt = occurredAt;
    this.objectType = objectType;
    this.objectId = objectId;
    this.metadata = metadata;
    this.attempts = attempts;
    this.nextAttemptAt = nextAttemptAt;
  }

  public static StatisticEventOutboxEntity of(
      UUID eventId,
      String eppn,
      EStatisticEventType eventType,
      String actorId,
      EUserCategory actorCategory,
      Instant occurredAt,
      String objectType,
      UUID objectId,
      Map<String, Object> metadata,
      int attempts,
      Instant nextAttemptAt) {
    return new StatisticEventOutboxEntity(
        eventId,
        eppn,
        eventType,
        actorId,
        actorCategory,
        occurredAt,
        objectType,
        objectId,
        metadata,
        attempts,
        nextAttemptAt);
  }
}
