package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import fr.avenirsesr.portfolio.common.security.infrastructure.adapter.model.AvenirsSecurityHeaders;
import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Sends the statistic events to the statistics service once the transaction is committed (or right
 * away outside of a transaction), on a dedicated bounded executor. Every failure is only logged.
 */
@Slf4j
public class StatisticEventHttpSender implements DisposableBean {
  private final WebClient webClient;
  private final String endpoint;
  private final String apiKey;
  private final Duration timeout;
  private final Executor executor;

  public StatisticEventHttpSender(
      WebClient webClient, String endpoint, String apiKey, Duration timeout, Executor executor) {
    this.webClient = webClient;
    this.endpoint = endpoint;
    this.apiKey = apiKey;
    this.timeout = timeout;
    this.executor = executor;
  }

  @TransactionalEventListener(fallbackExecution = true)
  public void onStatisticEventPublished(StatisticEventPublishedEvent event) {
    try {
      executor.execute(() -> send(event.request()));
    } catch (RejectedExecutionException e) {
      log.warn(
          "Statistic event [{}] {} dropped: the sending queue is full",
          event.request().eventType(),
          event.request().eventId());
    }
  }

  void send(StatisticEventCreationRequest request) {
    try {
      webClient
          .post()
          .uri(endpoint)
          .header(AvenirsSecurityHeaders.API_KEY, apiKey)
          .bodyValue(request)
          .retrieve()
          .toBodilessEntity()
          .block(timeout);
      log.debug("Statistic event [{}] {} sent", request.eventType(), request.eventId());
    } catch (Exception e) {
      log.warn(
          "Statistic event [{}] {} not sent: {}",
          request.eventType(),
          request.eventId(),
          e.getMessage());
    }
  }

  @Override
  public void destroy() {
    if (executor instanceof ThreadPoolTaskExecutor threadPoolTaskExecutor) {
      threadPoolTaskExecutor.shutdown();
    }
  }
}
