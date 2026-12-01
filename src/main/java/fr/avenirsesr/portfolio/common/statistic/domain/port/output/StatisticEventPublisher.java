package fr.avenirsesr.portfolio.common.statistic.domain.port.output;

import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;

/**
 * Publishes the usage events to the statistics service. Implementations never throw: a statistic
 * failure must not impact the business flow.
 */
public interface StatisticEventPublisher {

  /**
   * Publishes an event once the current transaction, if any, is committed.
   *
   * @param eppn eppn of the actor, only used to compute its pseudonymized id and never sent
   * @param payload the event
   */
  void publish(String eppn, StatisticEventPayload payload);
}
