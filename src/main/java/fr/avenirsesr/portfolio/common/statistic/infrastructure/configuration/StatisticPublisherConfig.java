package fr.avenirsesr.portfolio.common.statistic.infrastructure.configuration;

import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticScope;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticScopeResolver;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.client.BackOfficeStatisticScopeResolver;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.SpringStatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.StatisticEventHttpSender;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.StatisticEventOutboxRelay;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository.StatisticEventOutboxJpaRepository;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Enables the sending of the statistic events when {@code avenirs.statistics.enabled=true}. The
 * events are stored in the {@code statistic_event_outbox} table of the hosting service, which must
 * create it and scan the {@code fr.avenirsesr.portfolio.common.statistic} entities and
 * repositories. The scope of the actor is resolved from the back-office when {@code
 * avenirs.back-office.access.endpoint} and {@code avenirs.back-office.api-key} are configured. The
 * executor and the web client are private to the relay and the sender, so that the hosting service
 * keeps its own task executor and web client beans untouched.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "avenirs.statistics.enabled", havingValue = "true")
public class StatisticPublisherConfig {

  @Bean
  public StatisticActorIdGenerator statisticActorIdGenerator(
      @Value("${avenirs.statistics.actor-secret:}") String actorSecret) {
    return new StatisticActorIdGenerator(actorSecret);
  }

  @Bean
  public StatisticEventPublisher statisticEventPublisher(
      ApplicationEventPublisher applicationEventPublisher,
      StatisticActorIdGenerator statisticActorIdGenerator,
      StatisticEventOutboxJpaRepository statisticEventOutboxJpaRepository,
      @Value("${avenirs.statistics.outbox.retry-delay:1m}") Duration retryDelay) {
    return new SpringStatisticEventPublisher(
        applicationEventPublisher,
        statisticActorIdGenerator,
        statisticEventOutboxJpaRepository,
        retryDelay);
  }

  @Bean
  public StatisticScopeResolver statisticScopeResolver(
      @Value("${avenirs.back-office.access.endpoint:}") String accessEndpoint,
      @Value("${avenirs.back-office.api-key:}") String apiKey,
      @Value("${avenirs.statistics.timeout:2s}") Duration timeout) {
    if (accessEndpoint.isBlank() || apiKey.isBlank()) {
      return (eppn, category) -> StatisticScope.empty();
    }
    return new BackOfficeStatisticScopeResolver(
        WebClient.builder().build(), accessEndpoint, apiKey, timeout);
  }

  @Bean
  public StatisticEventHttpSender statisticEventHttpSender(
      StatisticScopeResolver statisticScopeResolver,
      @Value("${avenirs.statistics.events.endpoint:}") String endpoint,
      @Value("${avenirs.statistics.api-key:}") String apiKey,
      @Value("${avenirs.statistics.timeout:2s}") Duration timeout) {
    if (endpoint.isBlank() || apiKey.isBlank()) {
      throw new IllegalStateException(
          "avenirs.statistics.events.endpoint and avenirs.statistics.api-key are required when"
              + " the statistics are enabled");
    }
    return new StatisticEventHttpSender(
        WebClient.builder().build(), statisticScopeResolver, endpoint, apiKey, timeout);
  }

  @Bean
  public StatisticEventOutboxRelay statisticEventOutboxRelay(
      StatisticEventHttpSender statisticEventHttpSender,
      StatisticEventOutboxJpaRepository statisticEventOutboxJpaRepository,
      PlatformTransactionManager transactionManager,
      @Value("${avenirs.statistics.executor.core-size:2}") int coreSize,
      @Value("${avenirs.statistics.executor.max-size:4}") int maxSize,
      @Value("${avenirs.statistics.executor.queue-capacity:500}") int queueCapacity,
      @Value("${avenirs.statistics.outbox.retry-delay:1m}") Duration retryDelay,
      @Value("${avenirs.statistics.outbox.max-attempts:20}") int maxAttempts,
      @Value("${avenirs.statistics.outbox.batch-size:100}") int batchSize) {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setThreadNamePrefix("statistic-event-");
    executor.setCorePoolSize(coreSize);
    executor.setMaxPoolSize(maxSize);
    executor.setQueueCapacity(queueCapacity);
    executor.initialize();
    return new StatisticEventOutboxRelay(
        statisticEventHttpSender,
        statisticEventOutboxJpaRepository,
        new TransactionTemplate(transactionManager),
        executor,
        retryDelay,
        maxAttempts,
        batchSize);
  }
}
