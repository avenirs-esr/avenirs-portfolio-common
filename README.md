# avenirs-portfolio-common

Common module for Avenirs ePortfolio

## Features

This module provides shared components organized by feature:

```
src/main/java/fr/avenirsesr/portfolio/common/
├── configuration   Configuration for trace, etc. 
├── data            Data structures, DTOs, and mappers.
├── error           Exception handling and error management.
├── language        Internationalization and language support.
├── openapi         OpenAPI documentation configuration.
├── security        Spring security config and models.
├── seeder          Seeding feature, based on Faker or csv.
├── statistic       Usage events published to the statistics service.
├── temporal        Date, time, period, etc.
├── testutils       Utils classes for tests.
├── validation      Validation classes (mainly a placeholder at this step).
└── web             Context management and queries.
```

## Usage

For now, integrate this module as a Git submodule in your project. Once the code is stable, it will be available as a
Maven dependency.

### Current approach (Git submodule)

```bash
git submodule add https://github.com/your-org/avenirs-portfolio-common.git libs/avenirs-portfolio-common
```

Then add the module to your main project's `pom.xml`:

```xml

<modules>
    <module>libs/avenirs-portfolio-common</module>
</modules>
```

And add it as a dependency:

```xml

<dependency>
    <groupId>fr.avenirsesr.portfolio</groupId>
    <artifactId>avenirs-portfolio-common</artifactId>
    <version>${project.version}</version>
</dependency>
```

### Future approach (Maven dependency)

```xml

<dependency>
    <groupId>fr.avenirsesr.portfolio</groupId>
    <artifactId>avenirs-portfolio-common</artifactId>
    <version>1.0.0</version>
</dependency>
```

## Statistic events

A service publishes its usage events through the `StatisticEventPublisher` port:

```java
statisticEventPublisher.publish(
    eppn,
    StatisticEventPayload.of(
        EStatisticEventType.ACTIVITY_PUBLISHED,
        EUserCategory.STAFF,
        "ACTIVITY",
        activity.getId(),
        Map.of(StatisticEventMetadataKeys.INSTITUTION_ID, institutionId.toString())));
```

- The eppn is only used to compute the pseudonymized `actorId` (HMAC-SHA256 of the eppn trimmed
  and in lower case) and is never sent.
- The event is sent once the transaction is committed, asynchronously; a failure is only logged.
- Disabled by default. To enable it:

```properties
avenirs.statistics.enabled=true
avenirs.statistics.events.endpoint=http://localhost:10030/statistics/events
avenirs.statistics.api-key=<api key of the statistics service>
# Same secret in every emitting service, never changed once in production
avenirs.statistics.actor-secret=<secret>
# Optional
avenirs.statistics.timeout=2s
avenirs.statistics.executor.core-size=2
avenirs.statistics.executor.max-size=4
avenirs.statistics.executor.queue-capacity=500
```
