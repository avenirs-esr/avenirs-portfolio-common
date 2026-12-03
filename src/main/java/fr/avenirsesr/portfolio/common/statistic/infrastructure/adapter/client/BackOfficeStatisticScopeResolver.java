package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.client;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.security.infrastructure.adapter.model.AvenirsSecurityHeaders;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticScope;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticScopeResolver;
import java.time.Duration;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.reactive.function.client.WebClient;

/** Resolves the scope of an actor with {@code GET {access}/{eppn}/statistic-scope}. */
@Slf4j
public class BackOfficeStatisticScopeResolver implements StatisticScopeResolver {
  private final WebClient webClient;
  private final String accessEndpoint;
  private final String apiKey;
  private final Duration timeout;

  public BackOfficeStatisticScopeResolver(
      WebClient webClient, String accessEndpoint, String apiKey, Duration timeout) {
    this.webClient = webClient;
    this.accessEndpoint = accessEndpoint;
    this.apiKey = apiKey;
    this.timeout = timeout;
  }

  @Override
  public StatisticScope resolve(String eppn, EUserCategory category) {
    try {
      StatisticScopeResponse response =
          webClient
              .get()
              .uri(accessEndpoint + "/" + eppn + "/statistic-scope?category=" + category)
              .header(AvenirsSecurityHeaders.API_KEY, apiKey)
              .retrieve()
              .bodyToMono(StatisticScopeResponse.class)
              .block(timeout);
      return response == null
          ? StatisticScope.empty()
          : new StatisticScope(response.institutionId(), response.programId());
    } catch (Exception e) {
      log.warn("Statistic scope not resolved for category {}: {}", category, e.getMessage());
      return StatisticScope.empty();
    }
  }

  private record StatisticScopeResponse(UUID institutionId, UUID programId) {}
}
