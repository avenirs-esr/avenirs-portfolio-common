package fr.avenirsesr.portfolio.common.statistic.application.adapter.request;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticScope;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Body of {@code POST /statistics/events}, shared by the statistics service and its emitters. */
@Schema(requiredProperties = {"eventType", "actorId", "actorCategory", "occurredAt"})
public record StatisticEventCreationRequest(
    @Schema(description = "Optional emitter-side id making the recording idempotent") UUID eventId,
    @Schema(ref = "#/components/schemas/EStatisticEventType") EStatisticEventType eventType,
    @Schema(
            description =
                "Pseudonymized id of the actor (HMAC-SHA256 of its eppn), 64 characters at most",
            maxLength = StatisticActorIdGenerator.ACTOR_ID_LENGTH)
        String actorId,
    @Schema(ref = "#/components/schemas/EUserCategory") EUserCategory actorCategory,
    Instant occurredAt,
    @Schema(description = "Optional kind of the target of the action (xAPI object), e.g. ACTIVITY")
        String objectType,
    @Schema(description = "Optional identifier of the target of the action (xAPI object)")
        UUID objectId,
    @Schema(
            description =
                "Optional, limited complementary data. The institutionId and programId keys are"
                    + " provided only when the action is attached to an institution or a program")
        Map<String, Object> metadata) {

  public static StatisticEventCreationRequest of(String actorId, StatisticEventPayload payload) {
    return new StatisticEventCreationRequest(
        payload.eventId(),
        payload.eventType(),
        actorId,
        payload.actorCategory(),
        payload.occurredAt(),
        payload.objectType(),
        payload.objectId(),
        payload.metadata());
  }

  public StatisticEventCreationRequest withScope(StatisticScope scope) {
    Map<String, Object> scopedMetadata =
        metadata == null ? new HashMap<>() : new HashMap<>(metadata);
    scopedMetadata.putAll(scope.toMetadata());
    return new StatisticEventCreationRequest(
        eventId,
        eventType,
        actorId,
        actorCategory,
        occurredAt,
        objectType,
        objectId,
        scopedMetadata);
  }
}
