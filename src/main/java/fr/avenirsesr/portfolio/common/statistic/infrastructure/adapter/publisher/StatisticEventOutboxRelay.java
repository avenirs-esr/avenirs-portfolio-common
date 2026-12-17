package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.mapper.StatisticEventOutboxMapper;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventOutboxEntity;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository.StatisticEventOutboxJpaRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Sends the outbox events right after the commit, then retries the ones not recorded on schedule.
 * An event may be sent twice: the statistics service ignores an event id already recorded.
 */
@Slf4j
public class StatisticEventOutboxRelay implements DisposableBean {
  static final Duration MAX_RETRY_DELAY = Duration.ofHours(1);

  private final StatisticEventHttpSender sender;
  private final StatisticEventOutboxJpaRepository outboxRepository;
  private final TransactionOperations transactionOperations;
  private final Executor executor;
  private final Duration retryDelay;
  private final int maxAttempts;
  private final int batchSize;

  public StatisticEventOutboxRelay(
      StatisticEventHttpSender sender,
      StatisticEventOutboxJpaRepository outboxRepository,
      TransactionOperations transactionOperations,
      Executor executor,
      Duration retryDelay,
      int maxAttempts,
      int batchSize) {
    this.sender = sender;
    this.outboxRepository = outboxRepository;
    this.transactionOperations = transactionOperations;
    this.executor = executor;
    this.retryDelay = retryDelay;
    this.maxAttempts = maxAttempts;
    this.batchSize = batchSize;
  }

  @TransactionalEventListener(fallbackExecution = true)
  public void onStatisticEventPublished(StatisticEventPublishedEvent event) {
    try {
      executor.execute(() -> deliver(event));
    } catch (RejectedExecutionException e) {
      log.warn(
          "Statistic event [{}] {} left in the outbox: the sending queue is full",
          event.request().eventType(),
          event.request().eventId());
    }
  }

  @Scheduled(
      initialDelayString = "${avenirs.statistics.outbox.relay-interval:30s}",
      fixedDelayString = "${avenirs.statistics.outbox.relay-interval:30s}")
  public void relayDueEvents() {
    try {
      for (StatisticEventOutboxEntity entity : claimDueEvents()) {
        boolean delivered = deliver(StatisticEventOutboxMapper.INSTANCE.toPublishedEvent(entity));
        if (!delivered && entity.getAttempts() >= maxAttempts) {
          log.error(
              "Statistic event [{}] {} abandoned after {} attempts, left in the outbox",
              entity.getEventType(),
              entity.getEventId(),
              entity.getAttempts());
        }
      }
    } catch (RuntimeException e) {
      log.error("Statistic event outbox relay failed: {}", e.getMessage());
      log.debug("Full error details:", e);
    }
  }

  /** Commits the next attempt before sending, so that no lock is held during the HTTP calls. */
  List<StatisticEventOutboxEntity> claimDueEvents() {
    Instant now = Instant.now();
    List<StatisticEventOutboxEntity> claimed =
        transactionOperations.execute(
            status -> {
              List<StatisticEventOutboxEntity> due =
                  outboxRepository.findDueForUpdate(now, maxAttempts, Limit.of(batchSize));
              due.forEach(
                  entity -> {
                    entity.setAttempts(entity.getAttempts() + 1);
                    entity.setNextAttemptAt(now.plus(retryDelayAfter(entity.getAttempts())));
                  });
              return due;
            });
    return claimed == null ? List.of() : claimed;
  }

  Duration retryDelayAfter(int attempts) {
    Duration delay = retryDelay.multipliedBy(1L << Math.min(attempts - 1, 10));
    return delay.compareTo(MAX_RETRY_DELAY) > 0 ? MAX_RETRY_DELAY : delay;
  }

  boolean deliver(StatisticEventPublishedEvent event) {
    if (!sender.send(event)) {
      return false;
    }
    UUID eventId = event.request().eventId();
    try {
      outboxRepository.deleteById(eventId);
    } catch (RuntimeException e) {
      log.warn(
          "Statistic event {} sent but left in the outbox, it will be sent again: {}",
          eventId,
          e.getMessage());
    }
    return true;
  }

  @Override
  public void destroy() {
    if (executor instanceof ThreadPoolTaskExecutor threadPoolTaskExecutor) {
      threadPoolTaskExecutor.shutdown();
    }
  }
}
