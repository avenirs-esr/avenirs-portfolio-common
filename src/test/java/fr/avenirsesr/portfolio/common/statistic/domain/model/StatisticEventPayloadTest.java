package fr.avenirsesr.portfolio.common.statistic.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.avenirsesr.portfolio.common.data.domain.model.enums.EUserCategory;
import fr.avenirsesr.portfolio.common.statistic.domain.model.enums.EStatisticEventType;
import fr.avenirsesr.portfolio.common.testutils.BddLogger;
import java.util.HashMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class StatisticEventPayloadTest {

  @Nested
  class WhenCreatingAPayload {

    @Test
    void thenTheEventIdAndTheDateShouldBeGenerated() {
      BddLogger.given("An event type, a category and an object");
      var objectId = UUID.randomUUID();

      BddLogger.when("The payload is created");
      var payload =
          StatisticEventPayload.of(
              EStatisticEventType.TRACE_CREATED, EUserCategory.STUDENT, "TRACE", objectId, null);

      BddLogger.then("The event id and the date are generated and the metadata is empty");
      assertThat(payload.eventId()).isNotNull();
      assertThat(payload.occurredAt()).isNotNull();
      assertThat(payload.objectId()).isEqualTo(objectId);
      assertThat(payload.metadata()).isEmpty();
      assertThat(payload.isValid()).isTrue();
    }

    @Test
    void thenTheMetadataShouldBeAnImmutableCopyAcceptingNullValues() {
      BddLogger.given("A mutable metadata map with a null value");
      var metadata = new HashMap<String, Object>();
      metadata.put(StatisticEventMetadataKeys.PROGRAM_ID, null);

      BddLogger.when("The payload is created and the source map is modified");
      var payload =
          StatisticEventPayload.of(
              EStatisticEventType.ACTIVITY_PUBLISHED, EUserCategory.STAFF, null, null, metadata);
      metadata.put("other", "value");

      BddLogger.then("The payload keeps its own read-only copy");
      assertThat(payload.metadata()).containsOnlyKeys(StatisticEventMetadataKeys.PROGRAM_ID);
      assertThatThrownBy(() -> payload.metadata().put("key", "value"))
          .isInstanceOf(UnsupportedOperationException.class);
    }
  }

  @Nested
  class WhenCheckingTheValidity {

    @Test
    void thenAPayloadWithoutTypeOrCategoryShouldBeInvalid() {
      BddLogger.given("Payloads without type or without category");
      var withoutType = StatisticEventPayload.of(null, EUserCategory.STUDENT, null, null, null);
      var withoutCategory =
          StatisticEventPayload.of(EStatisticEventType.USER_LOGGED_IN, null, null, null, null);

      BddLogger.when("Their validity is checked");
      BddLogger.then("Both are invalid");
      assertThat(withoutType.isValid()).isFalse();
      assertThat(withoutCategory.isValid()).isFalse();
    }

    @Test
    void thenAPayloadWithTooManyMetadataEntriesShouldBeInvalid() {
      BddLogger.given("A payload with more metadata entries than allowed");
      var metadata =
          IntStream.rangeClosed(0, StatisticEventPayload.MAX_METADATA_ENTRIES)
              .boxed()
              .collect(Collectors.toMap(i -> "key" + i, i -> (Object) i));
      var payload =
          StatisticEventPayload.of(
              EStatisticEventType.USER_LOGGED_IN, EUserCategory.STUDENT, null, null, metadata);

      BddLogger.when("Its validity is checked");
      BddLogger.then("It is invalid");
      assertThat(payload.isValid()).isFalse();
    }
  }
}
