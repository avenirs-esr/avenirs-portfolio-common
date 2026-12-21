package fr.avenirsesr.portfolio.common.dataset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import liquibase.Contexts;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against PostgreSQL, with a service made of two tables written in a temporary directory. */
class DatasetIT {

  private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
  private static final String PARENT = "00000000-0000-0000-0000-000000000009";
  private static final String CHILD = "00000000-0000-0000-0000-000000000001";
  private static int databases;

  @TempDir Path resources;
  private ClassLoader previousClassLoader;
  private String database;

  @BeforeAll
  static void start() {
    POSTGRES.start();
  }

  @AfterAll
  static void stop() {
    POSTGRES.stop();
  }

  @BeforeEach
  void setUp() throws Exception {
    write(
        "db/changelog/db.changelog-master.xml",
        changelog("master", "<includeAll path=\"./generated\" relativeToChangelogFile=\"true\"/>"));
    migration(
        "2026-01-01",
        """
        CREATE TABLE dev.account (id uuid PRIMARY KEY, name varchar(50), secret varchar(80),
          born date, created_at timestamptz NOT NULL, parent_id uuid REFERENCES dev.account);
        CREATE TABLE dev.a_note (id uuid PRIMARY KEY, account_id uuid NOT NULL REFERENCES dev.account,
          content text, seen_at timestamp);
        CREATE TABLE dev.session (id uuid PRIMARY KEY)""");
    write("dataset/dataset.properties", "reference-date=2026-01-10\nexclude-tables=session\n");
    write("dataset/changelogs.txt", path("2026-01-01") + "\n");
    // The child comes first in the file, and a_note before account in the alphabet.
    write(
        "dataset/tables/account.csv",
        """
        id,born,created_at,name,parent_id,secret
        %s,2000-02-29,2026-01-10 08:00:00+00,"Zoé, ""Z""\",%s,${app.secret}
        %s,,2025-12-31 23:30:00+00,"",,
        """
            .formatted(CHILD, PARENT, PARENT));
    write(
        "dataset/tables/a_note.csv",
        """
        id,account_id,content,seen_at
        %s,%s,"two
        lines, ${not a property}",2026-01-09 12:00:00
        """
            .formatted(CHILD, CHILD));

    previousClassLoader = Thread.currentThread().getContextClassLoader();
    Thread.currentThread()
        .setContextClassLoader(
            new URLClassLoader(new URL[] {resources.toUri().toURL()}, previousClassLoader));
    database = newDatabase();
  }

  @AfterEach
  void restoreClassLoader() {
    Thread.currentThread().setContextClassLoader(previousClassLoader);
  }

  @Test
  void a_dataset_up_to_date_is_exported_identically() throws Exception {
    assertThat(outdatedFiles()).isEmpty();
  }

  @Test
  void a_new_migration_is_reported_then_applied_to_the_files() throws Exception {
    migration("2026-01-02", "ALTER TABLE dev.account RENAME COLUMN name TO full_name");
    // Sorts before the ones already in the dataset, as a branch merged late does.
    migration("2025-12-01", "CREATE TABLE dev.late (id int PRIMARY KEY)");

    assertThat(outdatedFiles()).containsExactly("changelogs.txt", "tables/account.csv");

    try (var connection = connect(newDatabase())) {
      maintenance().refresh(connection);
    }

    assertThat(outdatedFiles()).isEmpty();
    assertThat(read("dataset/tables/account.csv"))
        .startsWith("id,born,created_at,full_name,parent_id,secret\n")
        .contains("${app.secret}");
    assertThat(read("dataset/changelogs.txt").lines())
        .containsExactly(path("2025-12-01"), path("2026-01-01"), path("2026-01-02"));
  }

  @Test
  void a_changelog_removed_from_the_sources_is_refused() throws Exception {
    write("dataset/changelogs.txt", path("2026-01-01") + "\n" + path("2024-01-01") + "\n");

    assertThatThrownBy(this::outdatedFiles).hasMessageContaining(path("2024-01-01"));
  }

  @Test
  void an_empty_database_is_filled_once() throws Exception {
    createSchema();

    service(true).initialize();

    long days =
        ChronoUnit.DAYS.between(LocalDate.parse("2026-01-10"), LocalDate.now(Clock.systemUTC()));
    assertThat(value("SELECT name FROM dev.account WHERE id = '%s'".formatted(CHILD)))
        .isEqualTo("Zoé, \"Z\"");
    assertThat(value("SELECT secret FROM dev.account WHERE id = '%s'".formatted(CHILD)))
        .isEqualTo("s3cret");
    assertThat(value("SELECT content FROM dev.a_note")).contains("${not a property}");
    assertThat(value("SELECT born FROM dev.account WHERE id = '%s'".formatted(CHILD)))
        .isEqualTo("2000-02-29");
    assertThat(
            value(
                "SELECT extract(epoch FROM created_at - '2026-01-10 08:00:00+00') / 3600 = %d"
                        .formatted(days * 24)
                    + " FROM dev.account WHERE id = '%s'".formatted(CHILD)))
        .isEqualTo("t");
    assertThat(
            value(
                "SELECT name = '' AND secret IS NULL FROM dev.account WHERE id = '%s'"
                    .formatted(PARENT)))
        .isEqualTo("t");

    execute("DELETE FROM dev.a_note");
    service(true).initialize();

    assertThat(value("SELECT count(*) FROM dev.a_note")).isEqualTo("0");
  }

  @Test
  void a_loaded_database_is_exported_without_the_shift_of_the_dates() throws Exception {
    createSchema();
    write(
        "dataset/before-export.sql",
        "UPDATE account SET secret = '${app.secret}' WHERE secret IS NOT NULL;");
    service(true).initialize();
    Map<String, String> before =
        Map.of(
            "account", read("dataset/tables/account.csv"),
            "a_note", read("dataset/tables/a_note.csv"));

    try (var connection = connect(database)) {
      maintenance().export(connection);
    }

    assertThat(read("dataset/tables/account.csv")).isEqualTo(before.get("account"));
    assertThat(read("dataset/tables/a_note.csv")).isEqualTo(before.get("a_note"));
    assertThat(value("SELECT secret FROM dev.account WHERE id = '%s'".formatted(CHILD)))
        .as("the export leaves the database untouched")
        .isEqualTo("s3cret");
  }

  @Test
  void an_export_skips_the_excluded_tables_and_refuses_an_old_schema() throws Exception {
    createSchema();
    service(true).initialize();
    execute("INSERT INTO dev.session VALUES ('%s')".formatted(CHILD));
    try (var connection = connect(database)) {
      maintenance().export(connection);
    }
    assertThat(resources.resolve("dataset/tables/session.csv")).doesNotExist();

    migration("2026-01-02", "ALTER TABLE dev.account ADD COLUMN phone text");
    try (var connection = connect(database)) {
      assertThatThrownBy(() -> maintenance().export(connection)).hasMessageContaining("missing");
    }
  }

  @Test
  void a_disabled_dataset_only_initializes_the_reference_data() throws Exception {
    createSchema();

    service(false, () -> insertReference()).initialize();

    assertThat(value("SELECT string_agg(name, ',') FROM dev.account")).isEqualTo("reference");
  }

  @Test
  void a_failed_load_leaves_the_database_empty() throws Exception {
    createSchema();
    write("dataset/tables/unknown.csv", "id\n1\n");
    assertThatThrownBy(() -> service(true).initialize()).hasMessageContaining("unknown");

    Files.delete(resources.resolve("dataset/tables/unknown.csv"));
    write("dataset/tables/a_note.csv", "id,account_id\n%s,%s\n".formatted(CHILD, "not-a-uuid"));
    assertThatThrownBy(() -> service(true).initialize()).isInstanceOf(DatasetException.class);

    assertThat(value("SELECT count(*) FROM dev.account")).isEqualTo("0");
  }

  @Test
  void a_missing_property_is_reported() throws Exception {
    createSchema();
    write(
        "dataset/tables/account.csv",
        read("dataset/tables/account.csv").replace("${app.secret}", "${app.other}"));

    assertThatThrownBy(() -> service(true).initialize()).hasMessageContaining("app.other");
  }

  @Test
  void a_reset_restores_the_dataset_and_the_reference_data() throws Exception {
    createSchema();
    DatasetService service = service(true, this::insertReference);
    service.initialize();
    execute("UPDATE dev.account SET name = 'changed'");
    execute("INSERT INTO dev.session VALUES ('%s')".formatted(CHILD));

    service.reset();

    assertThat(value("SELECT count(*) FROM dev.account WHERE name = 'changed'")).isEqualTo("0");
    assertThat(value("SELECT count(*) FROM dev.account")).isEqualTo("3");
    assertThat(value("SELECT count(*) FROM dev.session")).isEqualTo("0");
  }

  @Test
  void a_failed_reset_keeps_the_data() throws Exception {
    createSchema();
    service(true).initialize();
    write("dataset/tables/a_note.csv", "id,account_id\n%s,%s\n".formatted(CHILD, "not-a-uuid"));

    assertThatThrownBy(() -> service(true).reset()).isInstanceOf(DatasetException.class);

    assertThat(value("SELECT count(*) FROM dev.a_note")).isEqualTo("1");
  }

  // --- a service: its schema, its database, its beans

  private void insertReference() {
    var source = dataSource();
    var connection = DataSourceUtils.getConnection(source);
    try (var statement = connection.createStatement()) {
      statement.execute(
          "INSERT INTO dev.account (id, name, created_at) VALUES (gen_random_uuid(), 'reference',"
              + " now())");
    } catch (SQLException e) {
      throw new IllegalStateException(e);
    }
  }

  private DriverManagerDataSource currentDataSource;

  private DriverManagerDataSource dataSource() {
    if (currentDataSource == null) {
      currentDataSource =
          new DriverManagerDataSource(
              url(database), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
    return currentDataSource;
  }

  private DatasetService service(boolean enabled, ReferenceData... referenceData) {
    var beans = new StaticListableBeanFactory();
    beans.addBean("dataSource", dataSource());
    beans.addBean("transactionManager", new DataSourceTransactionManager(dataSource()));
    for (int i = 0; i < referenceData.length; i++) {
      beans.addBean("referenceData" + i, referenceData[i]);
    }
    return new DatasetService(
        beans.getBeanProvider(DataSource.class),
        beans.getBeanProvider(PlatformTransactionManager.class),
        beans.getBeanProvider(ReferenceData.class),
        new MockEnvironment().withProperty("app.secret", "s3cret"),
        enabled,
        "dev");
  }

  private DatasetMaintenance maintenance() {
    return new DatasetMaintenance(resources.resolve("dataset"), "dev", Map.of());
  }

  private List<String> outdatedFiles() throws SQLException {
    try (var connection = connect(newDatabase())) {
      return maintenance().outdatedFiles(connection);
    }
  }

  private void createSchema() throws Exception {
    try (var connection = connect(database)) {
      var liquibase =
          new Liquibase(
              "db/changelog/db.changelog-master.xml",
              new ClassLoaderResourceAccessor(Thread.currentThread().getContextClassLoader()),
              new JdbcConnection(connection));
      liquibase.getDatabase().setDefaultSchemaName("dev");
      liquibase.update(new Contexts());
    }
  }

  private static String newDatabase() throws SQLException {
    String name = "test_" + ++databases;
    try (var connection = connect(POSTGRES.getDatabaseName());
        var statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + name);
    }
    try (var connection = connect(name);
        var statement = connection.createStatement()) {
      statement.execute("CREATE SCHEMA dev");
    }
    return name;
  }

  private static String url(String name) {
    return "jdbc:postgresql://%s:%d/%s"
        .formatted(POSTGRES.getHost(), POSTGRES.getMappedPort(5432), name);
  }

  private static Connection connect(String name) throws SQLException {
    return DriverManager.getConnection(url(name), POSTGRES.getUsername(), POSTGRES.getPassword());
  }

  private void execute(String sql) throws SQLException {
    try (var connection = connect(database);
        var statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private String value(String sql) throws SQLException {
    try (var connection = connect(database);
        var statement = connection.createStatement();
        var row = statement.executeQuery(sql)) {
      row.next();
      return row.getString(1);
    }
  }

  private static String path(String name) {
    return "src/main/resources/db/changelog/generated/" + name + ".xml";
  }

  private void migration(String name, String sql) throws IOException {
    write(
        "db/changelog/generated/" + name + ".xml",
        changelog(
            path(name),
            "<changeSet author=\"test\" id=\"" + name + "\"><sql>" + sql + "</sql></changeSet>"));
  }

  private static String changelog(String logicalPath, String content) {
    return """
    <databaseChangeLog logicalFilePath="%s"
        xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
        xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
        xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd">
    %s
    </databaseChangeLog>
    """
        .formatted(logicalPath, content);
  }

  private void write(String file, String content) throws IOException {
    Path target = resources.resolve(file);
    Files.createDirectories(target.getParent());
    Files.writeString(target, content);
  }

  private String read(String file) throws IOException {
    return Files.readString(resources.resolve(file));
  }
}
