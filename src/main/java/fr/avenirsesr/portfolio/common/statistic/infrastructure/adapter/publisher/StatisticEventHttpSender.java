package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import fr.avenirsesr.portfolio.common.security.infrastructure.adapter.model.AvenirsSecurityHeaders;
import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticScopeResolver;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.reactive.function.client.WebClient;

/** Sends a statistic event, with the scope of its actor added to its metadata. */
@Slf4j
public class StatisticEventHttpSender {
  private final WebClient webClient;
  private final StatisticScopeResolver scopeResolver;
  private final String endpoint;
  private final String apiKey;
  private final Duration timeout;

  public StatisticEventHttpSender(
      WebClient webClient,
      StatisticScopeResolver scopeResolver,
      String endpoint,
      String apiKey,
      Duration timeout) {
    this.webClient = webClient;
    this.scopeResolver = scopeResolver;
    this.endpoint = endpoint;
    this.apiKey = apiKey;
    this.timeout = timeout;
  }

  public boolean send(StatisticEventPublishedEvent event) {
    StatisticEventCreationRequest request = event.request();
    try {
      webClient
          .post()
          .uri(endpoint)
          .header(AvenirsSecurityHeaders.API_KEY, apiKey)
          .bodyValue(
              request.withScope(scopeResolver.resolve(event.eppn(), request.actorCategory())))
          .retrieve()
          .toBodilessEntity()
          .block(timeout);
      log.debug("Statistic event [{}] {} sent", request.eventType(), request.eventId());
      return true;
    } catch (Exception e) {
      log.warn(
          "Statistic event [{}] {} not sent: {}",
          request.eventType(),
          request.eventId(),
          e.getMessage());
      return false;
    }
  }
}
