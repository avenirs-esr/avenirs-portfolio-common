package fr.avenirsesr.portfolio.common.statistic.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatisticScopeTest {

  @Test
  void shouldProvideTheInstitutionAndTheProgramAsMetadata() {
    BddLogger.given("A scope with an institution and a program");
    UUID institutionId = UUID.randomUUID();
    UUID programId = UUID.randomUUID();
    var scope = new StatisticScope(institutionId, programId);

    BddLogger.when("It is converted to metadata");
    var metadata = scope.toMetadata();

    BddLogger.then("Both ids are provided as strings");
    assertThat(metadata)
        .isEqualTo(
            Map.of(
                StatisticEventMetadataKeys.INSTITUTION_ID, institutionId.toString(),
                StatisticEventMetadataKeys.PROGRAM_ID, programId.toString()));
  }

  @Test
  void shouldProvideNoMetadata_whenTheScopeIsEmpty() {
    BddLogger.given("An empty scope");
    BddLogger.when("It is converted to metadata");
    BddLogger.then("No metadata is provided");
    assertThat(StatisticScope.empty().toMetadata()).isEmpty();
  }
}
