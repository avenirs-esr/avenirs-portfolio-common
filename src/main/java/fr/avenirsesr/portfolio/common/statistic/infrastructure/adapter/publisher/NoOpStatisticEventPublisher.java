package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticEventPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Publisher used when the statistics are disabled ({@code avenirs.statistics.enabled}). */
@Slf4j
@Component
@ConditionalOnProperty(
    name = "avenirs.statistics.enabled",
    havingValue = "false",
    matchIfMissing = true)
public class NoOpStatisticEventPublisher implements StatisticEventPublisher {

  @Override
  public void publish(String eppn, StatisticEventPayload payload) {
    log.debug("Statistics disabled, event ignored: {}", payload);
  }
}
