package fr.avenirsesr.portfolio.common.statistic.infrastructure.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import fr.avenirsesr.portfolio.common.TestApplication;
import fr.avenirsesr.portfolio.common.statistic.domain.port.output.StatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.domain.service.StatisticActorIdGenerator;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.NoOpStatisticEventPublisher;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.StatisticEventHttpSender;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher.StatisticEventOutboxRelay;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(classes = TestApplication.class, properties = "spring.profiles.active=test")
class StatisticPublisherConfigDisabledTest {

  @Autowired private StatisticEventPublisher publisher;
  @Autowired private ApplicationContext context;

  @Test
  void thenTheNoOpPublisherShouldBeUsedWithoutAnyStatisticConfiguration() {
    BddLogger.given("No avenirs.statistics property");
    BddLogger.when("The context is started");
    BddLogger.then("The no-op publisher is used and neither sender, relay nor generator exists");
    assertThat(publisher).isInstanceOf(NoOpStatisticEventPublisher.class);
    assertThat(context.getBeansOfType(StatisticEventHttpSender.class)).isEmpty();
    assertThat(context.getBeansOfType(StatisticEventOutboxRelay.class)).isEmpty();
    assertThat(context.getBeansOfType(StatisticActorIdGenerator.class)).isEmpty();
  }
}
