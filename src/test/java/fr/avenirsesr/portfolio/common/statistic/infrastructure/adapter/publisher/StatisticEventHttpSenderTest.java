package fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.publisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.security.infrastructure.adapter.model.AvenirsSecurityHeaders;
import fr.avenirsesr.portfolio.common.statistic.application.adapter.request.StatisticEventCreationRequest;
import fr.avenirsesr.portfolio.common.statistic.domain.model.StatisticScope;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.statistic.infrastructure.adapter.model.StatisticEventPublishedEvent;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.net.ConnectException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

class StatisticEventHttpSenderTest {
  private static final String ENDPOINT = "http://statistics/statistics/events";
  private static final String API_KEY = "api-key";
  private static final String EPPN = "jane.doe@univ.fr";
  private static final UUID INSTITUTION_ID = UUID.randomUUID();
  private static final UUID PROGRAM_ID = UUID.randomUUID();

  private final List<ClientRequest> sentRequests = new ArrayList<>();

  private static StatisticEventCreationRequest request() {
    return new StatisticEventCreationRequest(
        UUID.randomUUID(),
        EStatisticEventType.TRACE_CREATED,
        "a".repeat(64),
        EUserCategory.STUDENT,
        Instant.parse("2026-11-20T10:00:00Z"),
        "TRACE",
        UUID.randomUUID(),
        Map.of("traceType", "FILE"));
  }

  private static Mono<ClientResponse> answering(HttpStatus status) {
    return Mono.just(ClientResponse.create(status).build());
  }

  private StatisticEventHttpSender sender(Mono<ClientResponse> response) {
    return new StatisticEventHttpSender(
        WebClient.builder()
            .exchangeFunction(
                clientRequest -> {
                  sentRequests.add(clientRequest);
                  return response;
                })
            .build(),
        (eppn, category) ->
            EPPN.equals(eppn) && category == EUserCategory.STUDENT
                ? new StatisticScope(INSTITUTION_ID, PROGRAM_ID)
                : StatisticScope.empty(),
        ENDPOINT,
        API_KEY,
        Duration.ofSeconds(1));
  }

  private static boolean send(
      StatisticEventHttpSender sender, StatisticEventCreationRequest request) {
    return sender.send(new StatisticEventPublishedEvent(EPPN, request));
  }

  private static String bodyOf(ClientRequest clientRequest) {
    var strategies = ExchangeStrategies.withDefaults();
    var message = new MockClientHttpRequest(HttpMethod.POST, ENDPOINT);
    clientRequest
        .body()
        .insert(
            message,
            new BodyInserter.Context() {
              @Override
              public List<HttpMessageWriter<?>> messageWriters() {
                return strategies.messageWriters();
              }

              @Override
              public Optional<ServerHttpRequest> serverRequest() {
                return Optional.empty();
              }

              @Override
              public Map<String, Object> hints() {
                return Map.of();
              }
            })
        .block();
    return message.getBodyAsString().block();
  }

  @Nested
  class WhenTheStatisticsServiceAcceptsTheEvent {

    @Test
    void thenItShouldPostTheEventWithTheApiKey() {
      BddLogger.given("A statistics service answering 201");
      var sender = sender(answering(HttpStatus.CREATED));
      var request = request();

      BddLogger.when("The event is sent");
      boolean recorded = send(sender, request);

      BddLogger.then(
          "The event is posted to the endpoint with the api key, the actor id and its scope");
      assertThat(recorded).isTrue();
      assertThat(sentRequests).hasSize(1);
      var sent = sentRequests.getFirst();
      assertThat(sent.method()).isEqualTo(HttpMethod.POST);
      assertThat(sent.url()).hasToString(ENDPOINT);
      assertThat(sent.headers().getFirst(AvenirsSecurityHeaders.API_KEY)).isEqualTo(API_KEY);
      assertThat(bodyOf(sent))
          .contains(request.eventId().toString())
          .contains("\"actorId\":\"" + request.actorId() + "\"")
          .contains("TRACE_CREATED")
          .contains("\"traceType\":\"FILE\"")
          .contains("\"institutionId\":\"" + INSTITUTION_ID + "\"")
          .contains("\"programId\":\"" + PROGRAM_ID + "\"")
          .doesNotContain(EPPN);
    }
  }

  @Nested
  class WhenTheStatisticsServiceFails {

    static Stream<Arguments> failures() {
      return Stream.of(
          Arguments.of("a server error", answering(HttpStatus.INTERNAL_SERVER_ERROR)),
          Arguments.of("a refused connection", Mono.error(new ConnectException("refused"))),
          Arguments.of("no answer before the timeout", Mono.never()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("failures")
    void thenTheFailureShouldBeReportedWithoutException(
        String failure, Mono<ClientResponse> response) {
      BddLogger.given("A statistics service failing with " + failure);
      var sender = sender(response);

      BddLogger.when("The event is sent");
      BddLogger.then("The event is posted, reported as not sent and no exception is thrown");
      assertThatCode(() -> assertThat(send(sender, request())).isFalse())
          .doesNotThrowAnyException();
      assertThat(sentRequests).hasSize(1);
    }
  }
}
