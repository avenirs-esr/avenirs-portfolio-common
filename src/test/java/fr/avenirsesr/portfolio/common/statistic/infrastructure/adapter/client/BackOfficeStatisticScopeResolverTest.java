package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.client;

import static org.assertj.core.api.Assertions.assertThat;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.security.infrastructure.adapter.model.AvenirsSecurityHeaders;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticScope;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.net.ConnectException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

class BackOfficeStatisticScopeResolverTest {
  private static final String ACCESS_ENDPOINT = "http://back-office/back-office/access";
  private static final String API_KEY = "api-key";
  private static final String EPPN = "jane.doe@univ.fr";

  private final List<ClientRequest> sentRequests = new ArrayList<>();

  private BackOfficeStatisticScopeResolver resolver(Mono<ClientResponse> response) {
    return new BackOfficeStatisticScopeResolver(
        WebClient.builder()
            .exchangeFunction(
                clientRequest -> {
                  sentRequests.add(clientRequest);
                  return response;
                })
            .build(),
        ACCESS_ENDPOINT,
        API_KEY,
        Duration.ofMillis(200));
  }

  @Nested
  class WhenTheBackOfficeResolvesTheScope {

    @Test
    void thenTheScopeShouldBeReturned() {
      BddLogger.given("A back-office resolving the scope of a student");
      UUID institutionId = UUID.randomUUID();
      UUID programId = UUID.randomUUID();
      var resolver =
          resolver(
              Mono.just(
                  ClientResponse.create(HttpStatus.OK)
                      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                      .body(
                          "{\"institutionId\":\"%s\",\"programId\":\"%s\"}"
                              .formatted(institutionId, programId))
                      .build()));

      BddLogger.when("The scope is resolved");
      StatisticScope scope = resolver.resolve(EPPN, EUserCategory.STUDENT);

      BddLogger.then("The scope is returned and the request carries the api key");
      assertThat(scope).isEqualTo(new StatisticScope(institutionId, programId));
      var sent = sentRequests.getFirst();
      assertThat(sent.method()).isEqualTo(HttpMethod.GET);
      assertThat(sent.url())
          .hasToString(ACCESS_ENDPOINT + "/" + EPPN + "/statistic-scope?category=STUDENT");
      assertThat(sent.headers().getFirst(AvenirsSecurityHeaders.API_KEY)).isEqualTo(API_KEY);
    }
  }

  @Nested
  class WhenTheBackOfficeFails {

    static Stream<Arguments> failures() {
      return Stream.of(
          Arguments.of(
              "a not found", Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND).build())),
          Arguments.of("a refused connection", Mono.error(new ConnectException("refused"))),
          Arguments.of("no answer before the timeout", Mono.never()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("failures")
    void thenAnEmptyScopeShouldBeReturned(String failure, Mono<ClientResponse> response) {
      BddLogger.given("A back-office failing with " + failure);
      var resolver = resolver(response);

      BddLogger.when("The scope is resolved");
      StatisticScope scope = resolver.resolve(EPPN, EUserCategory.STAFF);

      BddLogger.then("An empty scope is returned");
      assertThat(scope).isEqualTo(StatisticScope.empty());
    }
  }
}
