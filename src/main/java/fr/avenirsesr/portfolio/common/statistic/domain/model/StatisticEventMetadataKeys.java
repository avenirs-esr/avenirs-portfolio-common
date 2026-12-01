package fr.avenirsesr.portfolio.common.statistic.domain.model;

/**
 * Normalized metadata keys of a statistic event. They are only provided when the action is attached
 * to an institution or a program, e.g. an activity or a feedback, and their value is the identifier
 * as a string.
 */
public final class StatisticEventMetadataKeys {
  public static final String INSTITUTION_ID = "institutionId";
  public static final String PROGRAM_ID = "programId";

  private StatisticEventMetadataKeys() {}
}
