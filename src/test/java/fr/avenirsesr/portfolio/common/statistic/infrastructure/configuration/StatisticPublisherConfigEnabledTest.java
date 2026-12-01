package fr.avenirsesr.portfolio.common.statistic.infrastructure.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import fr.avenirsesr.portfolio.common.TestApplication;
import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticEventPayload;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.SpringStatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.StatisticEventHttpSender;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    classes = TestApplication.class,
    properties = {
      "spring.profiles.active=test",
      "avenirs.statistics.enabled=true",
      "avenirs.statistics.events.endpoint=http://localhost:1/statistics/events",
      "avenirs.statistics.api-key=api-key",
      "avenirs.statistics.actor-secret=secret",
      "avenirs.statistics.timeout=200ms"
    })
class StatisticPublisherConfigEnabledTest {
  private static final String EPPN = "jane.doe@univ.fr";

  @Autowired private StatisticEventPublisher publisher;
  @Autowired private TransactionTemplate transactionTemplate;
  @MockitoSpyBean private StatisticEventHttpSender sender;

  private static StatisticEventPayload payload() {
    return StatisticEventPayload.of(
        EStatisticEventType.USER_LOGGED_IN, EUserCategory.STUDENT, null, null, null);
  }

  @Test
  void thenTheSpringPublisherShouldBeUsed() {
    BddLogger.given("The statistics enabled");
    BddLogger.when("The publisher is injected");
    BddLogger.then("It is the Spring publisher");
    assertThat(publisher).isInstanceOf(SpringStatisticEventPublisher.class);
  }

  @Test
  void thenAnEventPublishedInACommittedTransactionShouldBeSent() {
    BddLogger.given("A transaction publishing an event");

    BddLogger.when("The transaction is committed");
    transactionTemplate.executeWithoutResult(status -> publisher.publish(EPPN, payload()));

    BddLogger.then("The event is handed over to the sender");
    verify(sender, timeout(2000))
        .onStatisticEventPublished(any(StatisticEventPublishedEvent.class));
  }

  @Test
  void thenAnEventPublishedInARolledBackTransactionShouldNotBeSent() {
    BddLogger.given("A transaction publishing an event");

    BddLogger.when("The transaction is rolled back");
    transactionTemplate.executeWithoutResult(
        status -> {
          publisher.publish(EPPN, payload());
          status.setRollbackOnly();
        });

    BddLogger.then("The event is never handed over to the sender");
    verify(sender, after(500).never())
        .onStatisticEventPublished(any(StatisticEventPublishedEvent.class));
  }

  @Test
  void thenAnEventPublishedOutsideOfATransactionShouldBeSent() {
    BddLogger.given("No transaction");

    BddLogger.when("An event is published");
    publisher.publish(EPPN, payload());

    BddLogger.then("The event is handed over to the sender right away");
    verify(sender, timeout(2000))
        .onStatisticEventPublished(any(StatisticEventPublishedEvent.class));
  }
}
