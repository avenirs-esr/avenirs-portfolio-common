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

The library is published on [GitHub Packages](https://github.com/avenirs-esr/avenirs-portfolio-common/packages)
and released automatically on each merge into `develop`: the version (`X.Y.Z`) is computed from the
conventional commits since the last release (`fix` → patch, `feat` → minor, `!` or `BREAKING CHANGE` →
major), then tagged, published and announced in a GitHub release.

### In a service

Declare the repository and the dependency in the `pom.xml`. The services use the latest release:

```xml
<properties>
    <avenirs-common.version>[1.0,)</avenirs-common.version>
</properties>

<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/avenirs-esr/avenirs-portfolio-common</url>
        <snapshots>
            <enabled>true</enabled>
        </snapshots>
    </repository>
</repositories>

<dependency>
    <groupId>fr.avenirsesr.portfolio</groupId>
    <artifactId>avenirs-portfolio-common</artifactId>
    <version>${avenirs-common.version}</version>
</dependency>
```

GitHub Packages requires a token even to read. Once per machine, create a GitHub token (classic) with
the `read:packages` scope only, and declare it in `~/.m2/settings.xml` under the server id `github`:

```xml
<settings>
  <servers>
    <server>
      <id>github</id>
      <username>YOUR_GITHUB_LOGIN</username>
      <password>YOUR_TOKEN</password>
    </server>
  </servers>
</settings>
```

The Dockerfile of a service reads the same file as a BuildKit secret:
`docker build --secret id=maven_settings,src=$HOME/.m2/settings.xml .`

### Work on common and a service together

- **Pull request on common:** its CI publishes `<branch>-SNAPSHOT` (e.g. `feat-3300-export-pdf-SNAPSHOT`),
  then builds and tests every downstream service against it (on its branch of the same name if it
  exists, `develop` otherwise). A failure blocks the merge.
- **Build a service against that branch:** `./mvnw verify -Davenirs-common.version=<branch>-SNAPSHOT`.
- **Local changes, not pushed:** `mvn install` in common (version `0.0.0-SNAPSHOT`), then in the service
  `mvn verify -Davenirs-common.version=0.0.0-SNAPSHOT`.

Once common is released, the services pick the new version at their next build: nothing to change in
their `pom.xml`.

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
- The event is stored in the `statistic_event_outbox` table in the transaction of the caller, sent
  asynchronously once the transaction is committed, and deleted once recorded. The events left in
  the outbox (statistics service unavailable, full queue, restart) are sent again by a scheduled
  relay, with a backoff, until `max-attempts`.
- The emitting service creates the `statistic_event_outbox` table and, when its main package does
  not cover `fr.avenirsesr.portfolio.common.statistic`, adds it to its `@EntityScan` and
  `@EnableJpaRepositories`.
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
avenirs.statistics.outbox.relay-interval=30s
avenirs.statistics.outbox.retry-delay=1m
avenirs.statistics.outbox.max-attempts=20
avenirs.statistics.outbox.batch-size=100
```
