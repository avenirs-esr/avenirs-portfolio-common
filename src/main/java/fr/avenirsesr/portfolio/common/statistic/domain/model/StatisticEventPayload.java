package fr.avenirsesr.portfolio.common.statistic.domain.model;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Usage event emitted by a service, without any identifying data about the actor: the pseudonymized
 * actor id is computed by the publisher.
 *
 * @param eventId identifier making the recording idempotent, generated when not provided
 * @param occurredAt date of the action, defaulted to now when not provided
 * @param objectType optional kind of the target of the action, e.g. ACTIVITY
 * @param objectId optional identifier of the target of the action
 * @param metadata optional complementary data, see {@link StatisticEventMetadataKeys}
 */
public record StatisticEventPayload(
    UUID eventId,
    EStatisticEventType eventType,
    EUserCategory actorCategory,
    Instant occurredAt,
    String objectType,
    UUID objectId,
    Map<String, Object> metadata) {

  public static final int MAX_METADATA_ENTRIES = 20;

  public StatisticEventPayload {
    eventId = eventId == null ? UUID.randomUUID() : eventId;
    occurredAt = occurredAt == null ? Instant.now() : occurredAt;
    metadata =
        metadata == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
  }

  public static StatisticEventPayload of(
      EStatisticEventType eventType,
      EUserCategory actorCategory,
      String objectType,
      UUID objectId,
      Map<String, Object> metadata) {
    return new StatisticEventPayload(
        null, eventType, actorCategory, null, objectType, objectId, metadata);
  }

  public boolean isValid() {
    return eventType != null && actorCategory != null && metadata.size() <= MAX_METADATA_ENTRIES;
  }
}
