package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model;

import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;

/**
 * Spring application event carrying a statistic event until the transaction is committed. The eppn
 * is only used to resolve the scope of the actor and is never sent.
 */
public record StatisticEventPublishedEvent(String eppn, StatisticEventCreationRequest request) {}
