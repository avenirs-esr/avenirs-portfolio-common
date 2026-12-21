# avenirs-portfolio-common

Common module for Avenirs ePortfolio

## Features

This module provides shared components organized by feature:

```
src/main/java/fr/avenirsesr/portfolio/common/
├── configuration   Configuration for trace, etc. 
├── dataset         Demo data loaded into an empty database, and data needed everywhere.
├── data            Data structures, DTOs, and mappers.
├── error           Exception handling and error management.
├── language        Internationalization and language support.
├── openapi         OpenAPI documentation configuration.
├── security        Spring security config and models.
├── seeder          Former seeding feature, about to be removed: use dataset.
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

## Demo dataset

A service ships its demo data as a dump of its database, one CSV file per table:

```
src/main/resources/dataset/
├── dataset.properties   reference-date, and exclude-tables (tables left out of the dump)
├── changelogs.txt       Liquibase changelogs the files are up to date with
├── before-export.sql    optional: run before an export, then rolled back
└── tables/<table>.csv
```

At startup, once Liquibase is done, the files are loaded if `seeder.enabled` is `true` and none of
these tables holds a row. Everything happens in one transaction, in the order of the foreign keys.

- **Dates**: the timestamps move by the number of days elapsed since `reference-date`, so that the
  data stays recent. Plain dates (`DATE`) do not move.
- **Secrets**: a value which is exactly `${some.property}` is replaced by the property.
- **Reset**: `DatasetService.reset()` empties the tables and loads the dataset again, all or nothing.

### Changing the data

Each service has a `scripts/dataset.sh` (Docker required) and a `DatasetIT`:

| Need | What to do |
|---|---|
| Fix a value, add a few rows | Edit the CSV files, then `./scripts/dataset.sh check` |
| Add a changelog | `./scripts/dataset.sh refresh`: the data is loaded in the former schema, the new changelogs are played on it, and the files are written again |
| Add a whole scenario | Create it with the application on the local srv-dev, then `./scripts/dataset.sh export` |

The CI fails when the files do not follow the changelogs. The files are sorted, so that the diff of a
pull request only shows what changed.

**Never export the database of a server**: the dataset holds fictional data only, no secret and no
personal data.

### Data needed in every environment

Roles, default configurations, catalogs… do not belong to the dataset: a component implements
`ReferenceData`. Its `initialize()` runs at each startup, demo data or not, and after a reset; it
must only add what is missing. `@Order` sets the order between components.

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
