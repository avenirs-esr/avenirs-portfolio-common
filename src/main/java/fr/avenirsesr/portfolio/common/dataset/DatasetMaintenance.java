package fr.avenirsesr.portfolio.common.dataset;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.changelog.ChangeSet;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import liquibase.resource.ClassLoaderResourceAccessor;

/**
 * Keeps the {@link Dataset} of a service up to date with its schema. Development tool, run by the
 * {@code DatasetIT} of each service (see the README): never used by a running service.
 */
public class DatasetMaintenance {

  private static final String MASTER = "db/changelog/db.changelog-master.xml";
  private static final String RESOURCES = "src/main/resources/";

  private final Path directory;
  private final String schemaName;
  private final Map<String, Object> changelogParameters;

  /**
   * @param directory dataset in the sources, {@code src/main/resources/dataset}
   * @param changelogParameters {@code spring.liquibase.parameters} of the service
   */
  public DatasetMaintenance(
      Path directory, String schemaName, Map<String, Object> changelogParameters) {
    this.directory = directory;
    this.schemaName = schemaName;
    this.changelogParameters = changelogParameters;
  }

  /**
   * What the {@code DatasetIT} of a service runs. The system property {@code dataset} chooses:
   *
   * <ul>
   *   <li>nothing: fails when the files are not up to date with the changelogs;
   *   <li>{@code refresh}: {@link #refresh};
   *   <li>{@code export}: {@link #export} of the database {@code dataset.url}, user {@code
   *       dataset.user}, password in the environment variable {@code DATASET_PASSWORD}.
   * </ul>
   *
   * @param emptyDatabase temporary database
   */
  public void run(Connection emptyDatabase) {
    String action = System.getProperty("dataset", "check");
    switch (action) {
      case "check" -> {
        List<String> outdated = outdatedFiles(emptyDatabase);
        if (!outdated.isEmpty()) {
          throw new DatasetException(
              "The dataset is not up to date with the changelogs. Run ./scripts/dataset.sh refresh, then commit "
                  + directory
                  + ". Outdated files: "
                  + outdated);
        }
      }
      case "refresh" -> refresh(emptyDatabase);
      case "export" -> {
        try (Connection connection =
            DriverManager.getConnection(
                System.getProperty("dataset.url"),
                System.getProperty("dataset.user"),
                System.getenv("DATASET_PASSWORD"))) {
          export(connection);
        } catch (SQLException e) {
          throw new DatasetException("Cannot connect to the database to export", e);
        }
      }
      default -> throw new DatasetException("Unknown dataset action: " + action);
    }
  }

  /**
   * Replays the life of a real database: schema of the files, load, new migrations, export. The
   * migrations transform the data the way they will in production.
   *
   * @param connection empty database
   */
  public void refresh(Connection connection) {
    upgradeAndExport(connection, directory);
  }

  /**
   * Replaces the files with the content of a database, for instance the local one after some
   * changes made in the application. Its schema must be the one of the sources.
   */
  public void export(Connection connection) {
    try {
      Database database = database(connection);
      List<String> changelogs = changelogs(liquibase(MASTER, database));
      long pending =
          liquibase(MASTER, database)
              .listUnrunChangeSets(new Contexts(), new LabelExpression())
              .size();
      if (pending > 0) {
        throw new DatasetException(
            pending + " migrations are missing in this database: start the service on it first");
      }
      write(connection, directory, changelogs);
    } catch (LiquibaseException e) {
      throw new DatasetException("Cannot export the dataset: " + e.getMessage(), e);
    }
  }

  /**
   * Files a refresh would change, none when the dataset is up to date.
   *
   * @param connection empty database
   */
  public List<String> outdatedFiles(Connection connection) {
    try {
      Path fresh = Files.createTempDirectory("dataset");
      upgradeAndExport(connection, fresh);
      Map<String, String> expected = contents(fresh);
      Map<String, String> actual = contents(directory);
      Set<String> names = new TreeSet<>(expected.keySet());
      names.addAll(actual.keySet());
      return names.stream()
          .filter(name -> !Objects.equals(expected.get(name), actual.get(name)))
          .toList();
    } catch (IOException e) {
      throw new DatasetException("Cannot compare the dataset", e);
    }
  }

  private void upgradeAndExport(Connection connection, Path target) {
    Dataset dataset = Dataset.fromDirectory(directory);
    try {
      Database database = database(connection);
      List<String> changelogs = changelogs(liquibase(MASTER, database));
      Collection<String> removed = new ArrayList<>(dataset.changelogs());
      removed.removeAll(changelogs);
      if (!removed.isEmpty()) {
        throw new DatasetException(
            "Changelogs of the dataset no longer in the sources: " + removed);
      }
      // One by one: the ones merged since then may sort before the ones already in the dataset.
      for (String changelog : dataset.changelogs()) {
        liquibase(changelog.replaceFirst("^" + RESOURCES, ""), database).update(new Contexts());
      }
      connection.setAutoCommit(false);
      new DatasetLoader(connection, schemaName).loadRaw(dataset);
      connection.commit();
      liquibase(MASTER, database).update(new Contexts());
      connection.commit();
      write(connection, target, changelogs);
    } catch (LiquibaseException | SQLException e) {
      throw new DatasetException("Cannot upgrade the dataset: " + e.getMessage(), e);
    }
  }

  private void write(Connection connection, Path target, List<String> changelogs) {
    new DatasetExporter(connection, schemaName)
        .export(Dataset.fromDirectory(directory), target.resolve(Dataset.TABLES));
    try {
      Files.writeString(target.resolve(Dataset.CHANGELOGS), String.join("\n", changelogs) + "\n");
    } catch (IOException e) {
      throw new DatasetException("Cannot write " + target, e);
    }
  }

  private Database database(Connection connection) throws LiquibaseException {
    Database database =
        DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));
    database.setDefaultSchemaName(schemaName);
    return database;
  }

  private Liquibase liquibase(String changelog, Database database) {
    var liquibase =
        new Liquibase(
            changelog,
            new ClassLoaderResourceAccessor(Thread.currentThread().getContextClassLoader()),
            database);
    changelogParameters.forEach(liquibase::setChangeLogParameter);
    return liquibase;
  }

  private static List<String> changelogs(Liquibase master) throws LiquibaseException {
    return master.getDatabaseChangeLog().getChangeSets().stream()
        .map(ChangeSet::getFilePath)
        .distinct()
        .toList();
  }

  private static Map<String, String> contents(Path directory) throws IOException {
    Map<String, String> contents = new TreeMap<>();
    contents.put(Dataset.CHANGELOGS, Files.readString(directory.resolve(Dataset.CHANGELOGS)));
    try (var files = Files.list(directory.resolve(Dataset.TABLES))) {
      for (Path file : files.toList()) {
        contents.put(Dataset.TABLES + file.getFileName(), Files.readString(file));
      }
    }
    return contents;
  }
}
