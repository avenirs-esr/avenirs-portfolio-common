package fr.avenirsesr.portfolio.common.seeder.infrastructure.configuration;

import fr.avenirsesr.portfolio.common.seeder.domain.port.output.SharedDataGenerator;
import fr.avenirsesr.portfolio.common.seeder.infrastructure.adapter.data.ESeederSource;
import fr.avenirsesr.portfolio.common.seeder.infrastructure.adapter.data.SharedFakerDataGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass(name = "net.datafaker.Faker")
public class SharedDataGeneratorConfig {
  @Value("${seeder.source:CSV}")
  private ESeederSource seederSource;

  @Bean
  public SharedDataGenerator sharedDataGenerator() {
    return switch (seederSource) {
      case FAKER, CSV -> new SharedFakerDataGenerator();
    };
  }
}
