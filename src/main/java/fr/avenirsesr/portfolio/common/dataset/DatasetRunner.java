package fr.avenirsesr.portfolio.common.dataset;

import fr.avenirsesr.portfolio.common.seeder.infrastructure.configuration.SeedingState;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Fills the database at startup, before the service is declared ready. A failure stops it. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
class DatasetRunner implements ApplicationRunner {

  private final DatasetService datasetService;
  private final SeedingState seedingState;

  @Override
  public void run(ApplicationArguments args) {
    datasetService.initialize();
    if (Dataset.fromClasspath().isPresent()) {
      seedingState.markCompleted();
    }
  }
}
