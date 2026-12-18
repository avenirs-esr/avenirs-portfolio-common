package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.repository;

import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventOutboxEntity;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

public interface StatisticEventOutboxJpaRepository
    extends JpaRepository<StatisticEventOutboxEntity, UUID> {

  /**
   * Lock timeout {@code -2}: {@code FOR UPDATE SKIP LOCKED}, so that instances never share events.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
  @Query(
      """
      select e from StatisticEventOutboxEntity e
      where e.nextAttemptAt <= :now and e.attempts < :maxAttempts
      order by e.nextAttemptAt
      """)
  List<StatisticEventOutboxEntity> findDueForUpdate(Instant now, int maxAttempts, Limit limit);
}
