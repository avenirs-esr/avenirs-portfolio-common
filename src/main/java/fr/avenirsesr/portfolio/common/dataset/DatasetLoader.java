package fr.avenirsesr.portfolio.common.dataset;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.PGConnection;
import org.springframework.core.io.Resource;

/**
 * Copies the CSV files into the tables, within the transaction of the connection. Each file goes
 * through a temporary table, where the values are adapted:
 *
 * <ul>
 *   <li>the timestamps move by the number of days elapsed since the reference date, so that the
 *       data keeps its age; the plain dates do not move;
 *   <li>a text equal to <code>${property}</code> is replaced by the property, which keeps the
 *       secrets out of the files.
 * </ul>
 */
@Slf4j
class DatasetLoader {

  static final String SHIFT_COMMENT = "dataset-shift-days=";

  private static final String STAGE = "dataset_stage";

  private final DatasetSchema schema;

  DatasetLoader(Connection connection, String schemaName) {
    this.schema = new DatasetSchema(connection, schemaName);
  }

  /** Loads the files as they are: no shift, no property. */
  void loadRaw(Dataset dataset) {
    load(dataset, 0, null);
  }

  void load(Dataset dataset, LocalDate today, UnaryOperator<String> propertyResolver) {
    load(dataset, ChronoUnit.DAYS.between(dataset.referenceDate(), today), propertyResolver);
  }

  private void load(Dataset dataset, long shiftDays, UnaryOperator<String> propertyResolver) {
    try {
      List<String> tables = schema.tables();
      List<String> unknown =
          dataset.tables().keySet().stream().filter(table -> !tables.contains(table)).toList();
      if (!unknown.isEmpty()) {
        throw new DatasetException(
            "The dataset has files for unknown tables " + unknown + ": refresh it");
      }
      for (String table : tables) {
        Resource file = dataset.tables().get(table);
        if (file != null) {
          log.debug(
              "{} rows loaded in {}", loadTable(table, file, shiftDays, propertyResolver), table);
        }
      }
      rememberShift(shiftDays);
    } catch (SQLException | IOException e) {
      throw new DatasetException("Cannot load the dataset: " + e.getMessage(), e);
    }
  }

  private int loadTable(
      String table, Resource file, long shiftDays, UnaryOperator<String> propertyResolver)
      throws SQLException, IOException {
    Map<String, DatasetSchema.Column> known =
        schema.columns(table).stream()
            .collect(Collectors.toMap(DatasetSchema.Column::name, column -> column));
    List<DatasetSchema.Column> columns = new ArrayList<>();
    for (String name : header(file)) {
      if (!known.containsKey(name)) {
        throw new DatasetException(
            "Unknown column " + name + " in the dataset file of " + table + ": refresh it");
      }
      columns.add(known.get(name));
    }
    String names =
        columns.stream()
            .map(column -> DatasetSchema.quote(column.name()))
            .collect(Collectors.joining(", "));

    schema.execute(
        "CREATE TEMP TABLE %s ON COMMIT DROP AS SELECT %s FROM %s WITH NO DATA"
            .formatted(STAGE, names, schema.qualified(table)));
    try (var input = file.getInputStream()) {
      schema
          .connection()
          .unwrap(PGConnection.class)
          .getCopyAPI()
          .copyIn(
              "COPY %s (%s) FROM STDIN (FORMAT csv, HEADER true, ENCODING 'UTF8')"
                  .formatted(STAGE, names),
              input);
    }
    if (propertyResolver != null) {
      for (DatasetSchema.Column column : columns) {
        if (column.isText()) {
          resolveProperties(column.name(), propertyResolver);
        }
      }
    }
    String values =
        columns.stream()
            .map(
                column ->
                    column.isTimestamp() && shiftDays != 0
                        ? "%s + INTERVAL '%d hours'"
                            .formatted(DatasetSchema.quote(column.name()), shiftDays * 24)
                        : DatasetSchema.quote(column.name()))
            .collect(Collectors.joining(", "));
    int rows;
    // One statement: a row may point at another one of the same table, whatever their order.
    try (var statement = schema.connection().createStatement()) {
      rows =
          statement.executeUpdate(
              "INSERT INTO %s (%s) SELECT %s FROM %s"
                  .formatted(schema.qualified(table), names, values, STAGE));
    }
    schema.execute("DROP TABLE " + STAGE);
    return rows;
  }

  private void resolveProperties(String column, UnaryOperator<String> propertyResolver)
      throws SQLException {
    String name = DatasetSchema.quote(column);
    List<String> placeholders = new ArrayList<>();
    schema.query(
        "SELECT DISTINCT %s::text FROM %s WHERE %s::text ~ '^\\$\\{[A-Za-z0-9._-]+\\}$'"
            .formatted(name, STAGE, name),
        row -> placeholders.add(row.getString(1)));
    for (String placeholder : placeholders) {
      try (var update =
          schema
              .connection()
              .prepareStatement(
                  "UPDATE %s SET %s = ? WHERE %s::text = ?".formatted(STAGE, name, name))) {
        update.setString(1, propertyResolver.apply(placeholder));
        update.setString(2, placeholder);
        update.executeUpdate();
      }
    }
  }

  /** The export removes the shift: without it, every timestamp would change in the files. */
  private void rememberShift(long shiftDays) throws SQLException {
    List<String> changelog = new ArrayList<>();
    schema.query(
        "SELECT to_regclass(?)::text",
        row -> changelog.add(row.getString(1)),
        schema.qualified("databasechangelog"));
    if (changelog.stream().anyMatch(Objects::nonNull)) {
      schema.execute(
          "COMMENT ON TABLE %s IS '%s%d'"
              .formatted(schema.qualified("databasechangelog"), SHIFT_COMMENT, shiftDays));
    }
  }

  private static List<String> header(Resource file) throws IOException {
    try (var reader =
        new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
      String line = reader.readLine();
      if (line == null || line.isBlank()) {
        throw new DatasetException("Empty dataset file " + file.getDescription());
      }
      return Arrays.stream(line.split(",")).map(name -> name.replace("\"", "").trim()).toList();
    }
  }
}
