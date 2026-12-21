# 📦 Changelog

This file tracks all notable changes to this repository, following
the [Keep a Changelog](https://keepachangelog.com/en/1.0.0/) format
and [Conventional Commits](https://www.conventionalcommits.org/) standard.

---

## [Unreleased]

- **Demo dataset**
    - New `dataset` package: a service ships its demo data as one CSV file per table
      (`src/main/resources/dataset`), loaded at startup into an empty database, in one transaction.
      `DatasetService.reset()` empties the database and loads it again.
    - `ReferenceData`: data needed in every environment, added at each startup when missing.
    - `DatasetMaintenance`: checks that the files follow the Liquibase changelogs, plays the new
      changelogs on them, or exports a local database. Used by a test of each service.
    - **Breaking:** the former seeding code is removed: `DataGeneratorProvider`, `SharedDataGenerator`,
      `CsvReader`, `SharedDataGeneratorConfig`, `FileStorageServiceMock`, the `FileReader` of the
      `seeder` package (use the one of `utils`), and the `datafaker` dependency. `SeedingState` and
      `GET /health/seeding` stay.

- **Statistic events**
    - `EStatisticEventType` lists the collected usage events; the `statistic-event:record`,
      `statistic-event:read` and `statistic-source:read` permissions are granted to
      `ROLE_SUPER_ADMIN`.
    - `StatisticEventPublisher` port: a service publishes a `StatisticEventPayload` with the eppn of
      its actor. The eppn is only used to compute a pseudonymized `actorId` (HMAC-SHA256 of the eppn
      trimmed and in lower case, with
      `avenirs.statistics.actor-secret`) and is never sent.
    - The event is sent to the statistics service once the transaction is committed (right away
      outside of a transaction), on a dedicated bounded executor. A failure is only logged and never
      reaches the business flow; nothing is sent when the transaction is rolled back.
    - `StatisticEventMetadataKeys`: optional `institutionId` / `programId` metadata keys.
    - The scope of the actor (`StatisticScope`: its single institution and program) is resolved
      from the back-office (`GET {avenirs.back-office.access.endpoint}/{eppn}/statistic-scope`) by
      the sending thread and added to the metadata. Without back-office configuration, or when the
      back-office fails, the event is sent without scope.
    - `StatisticEventCreationRequest`: body of `POST /statistics/events`, shared by the statistics
      service and its emitters.
- **Update process**
    - Disabled by default: without `avenirs.statistics.enabled=true`, a no-op publisher is used and
      no property is needed. When enabled, declare `avenirs.statistics.events.endpoint`,
      `avenirs.statistics.api-key` and `avenirs.statistics.actor-secret` (same secret in every
      emitting service); optional: `avenirs.statistics.timeout` (2s),
      `avenirs.statistics.executor.core-size` (2), `max-size` (4), `queue-capacity` (500).

## [v1.5.0] - 2026-11-17

- **File registry**
    - The file registry moves here from `avenirs-portfolio-api`, so that every service can register
      and store the files it owns: the `File` model, its entity and repository, the local, S3 and
      seeding storage backends, `LocalFileClient`, and the `AbstractFileController` and
      `AbstractStorageController` a service extends with its own routes.
    - Its beans are wired only where `file.registry.enabled=true`. A service that owns no file has
      nothing to declare.
    - The uploader is resolved through the `FileUploaderProvider` port, implemented by each service
      against its own notion of a current user.
    - File content travels as a `FileContent`, an openable stream, instead of a byte array.
- **Update process**
    - A service embedding these sources must declare the `software.amazon.awssdk:s3` dependency,
      needed to compile the S3 backend.

## [v1.4.0]

- Combined security filters, hmac or Api key, to be usable by the frontend or another microservice.

## [v1.3.1]

- Seeder for avenirs portfolio API moved in the associated repository.
- Missing property for the seeder added in the test property file.
- husky pre push patched adapted to check on ly not already pushed commit message (the merge commit can be not
  compliant)

## [v1.2.0] - 2025-10-01

- Shared objects for back office.

## [v1.1.0] - 2025-09-23

- Feature security fetched from avenirs-portfolio-ap.

## [v1.0.0] - 2025-09-12

- ✨ **Repository initialization**
    - Commitlint and husky,
    - Changelog,
    - sdkman,
    - nvm,
    - linter,
    - tests.

## Features

Note: for this first version, the files have been moved from the shared feature of avenirs-portfolio-api and reorganized
into features.

```
src/main/java/fr/avenirsesr/portfolio/common/
├── data        Data structures, DTOs, and mappers.
├── error       Exception handling and error management.
├── language    Internationalization and language support.
├── openapi     OpenAPI documentation configuration.
├── temporal    Date, time, period, etc.
├── testutils   Utils classes for tests.
├── validation  Validation classes (mainly a placeholder at this step).
└── web         Context management and queries.
```
