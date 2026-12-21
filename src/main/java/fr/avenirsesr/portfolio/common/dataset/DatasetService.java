package fr.avenirsesr.portfolio.common.dataset;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Fills the database with the {@link Dataset} and the {@link ReferenceData} of the service. */
@Slf4j
@Service
public class DatasetService {

  /** Same key for every instance of a service, which has its own database. */
  private static final long LOCK_KEY = 4_702_111_234L;

  private final ObjectProvider<DataSource> dataSource;
  private final ObjectProvider<PlatformTransactionManager> transactionManager;
  private final ObjectProvider<ReferenceData> referenceData;
  private final Environment environment;
  private final boolean enabled;
  private final String schemaName;

  public DatasetService(
      ObjectProvider<DataSource> dataSource,
      ObjectProvider<PlatformTransactionManager> transactionManager,
      ObjectProvider<ReferenceData> referenceData,
      Environment environment,
      @Value("${seeder.enabled:false}") boolean enabled,
      @Value("${seeder.schema:dev}") String schemaName) {
    this.dataSource = dataSource;
    this.transactionManager = transactionManager;
    this.referenceData = referenceData;
    this.environment = environment;
    this.enabled = enabled;
    this.schemaName = schemaName;
  }

  /**
   * At startup: loads the dataset if it is enabled ({@code seeder.enabled}) and if none of its
   * tables holds a row, then completes the reference data.
   */
  public void initialize() {
    Optional<Dataset> dataset = Dataset.fromClasspath();
    if (dataset.isPresent() && enabled) {
      inTransaction(() -> loadIfEmpty(dataset.get()));
    } else if (dataset.isPresent()) {
      log.info("Dataset disabled: skipped");
    }
    referenceData.orderedStream().forEach(reference -> inTransaction(reference::initialize));
  }

  /** Empties every table and starts again from the dataset. All or nothing. */
  public void reset() {
    Dataset dataset =
        Dataset.fromClasspath()
            .orElseThrow(() -> new DatasetException("This service has no dataset"));
    inTransaction(
        () -> {
          withConnection(
              connection -> {
                lock(connection);
                truncate(connection);
                load(connection, dataset);
              });
          referenceData.orderedStream().forEach(ReferenceData::initialize);
        });
    log.info("✔ Database reset");
  }

  private void loadIfEmpty(Dataset dataset) {
    withConnection(
        connection -> {
          lock(connection);
          var schema = new DatasetSchema(connection, schemaName);
          for (String table : dataset.tables().keySet()) {
            if (!schema.isEmpty(table)) {
              log.info("Table {} already holds data: dataset skipped", table);
              return;
            }
          }
          load(connection, dataset);
        });
  }

  private void load(Connection connection, Dataset dataset) {
    new DatasetLoader(connection, schemaName)
        .load(dataset, LocalDate.now(Clock.systemUTC()), environment::resolveRequiredPlaceholders);
    log.info("✔ Dataset loaded ({} tables)", dataset.tables().size());
  }

  private void truncate(Connection connection) throws SQLException {
    var schema = new DatasetSchema(connection, schemaName);
    List<String> tables = schema.tables();
    if (!tables.isEmpty()) {
      schema.execute(
          "TRUNCATE TABLE "
              + tables.stream().map(schema::qualified).collect(Collectors.joining(", ")));
    }
  }

  /** Two instances starting together: the second one waits, then finds the tables filled. */
  private static void lock(Connection connection) throws SQLException {
    try (var statement = connection.createStatement()) {
      statement.execute("SELECT pg_advisory_xact_lock(" + LOCK_KEY + ")");
    }
  }

  private void inTransaction(Runnable work) {
    new TransactionTemplate(transactionManager.getObject())
        .executeWithoutResult(status -> work.run());
  }

  private interface ConnectionWork {
    void run(Connection connection) throws SQLException;
  }

  private void withConnection(ConnectionWork work) {
    DataSource source = dataSource.getObject();
    Connection connection = DataSourceUtils.getConnection(source);
    try {
      work.run(connection);
    } catch (SQLException e) {
      throw new DatasetException("Dataset failure: " + e.getMessage(), e);
    } finally {
      DataSourceUtils.releaseConnection(connection, source);
    }
  }
}
