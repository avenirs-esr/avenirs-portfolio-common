package fr.avenirsesr.portfolio.common.statistic.domain.port.output;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticScope;

/**
 * Resolves the scope of the actor of a statistic event. Implementations never throw and return
 * {@link StatisticScope#empty()} when the scope cannot be resolved.
 */
@FunctionalInterface
public interface StatisticScopeResolver {

  StatisticScope resolve(String eppn, EUserCategory category);
}
