package fr.avenirsesr.portfolio.common.statistic.domain.model;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Institution and program an actor is attached to, each one only provided when it is unique.
 *
 * @param institutionId the single institution of the actor, null when none or several
 * @param programId the single program of the actor, null when none or several
 */
public record StatisticScope(UUID institutionId, UUID programId) {

  public static StatisticScope empty() {
    return new StatisticScope(null, null);
  }

  public Map<String, Object> toMetadata() {
    Map<String, Object> metadata = new HashMap<>();
    if (institutionId != null) {
      metadata.put(StatisticEventMetadataKeys.INSTITUTION_ID, institutionId.toString());
    }
    if (programId != null) {
      metadata.put(StatisticEventMetadataKeys.PROGRAM_ID, programId.toString());
    }
    return metadata;
  }
}
