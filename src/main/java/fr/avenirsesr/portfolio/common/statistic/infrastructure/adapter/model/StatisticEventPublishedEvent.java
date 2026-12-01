package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model;

import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;

/** Spring application event carrying a statistic event until the transaction is committed. */
public record StatisticEventPublishedEvent(StatisticEventCreationRequest request) {}
