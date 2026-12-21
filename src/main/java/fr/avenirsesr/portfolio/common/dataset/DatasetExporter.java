package fr.avenirsesr.portfolio.common.dataset;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.postgresql.PGConnection;

/**
 * Writes the tables as CSV files that only change where the data does: rows sorted by primary key,
 * columns in a fixed order, timestamps in UTC and relative to the reference date.
 */
class DatasetExporter {

  private final DatasetSchema schema;

  DatasetExporter(Connection connection, String schemaName) {
    this.schema = new DatasetSchema(connection, schemaName);
  }

  /** The database is left untouched: everything is rolled back, before-export.sql included. */
  void export(Dataset dataset, Path directory) {
    Connection connection = schema.connection();
    try {
      boolean autoCommit = connection.getAutoCommit();
      connection.setAutoCommit(false);
      try {
        schema.execute("SET LOCAL TIME ZONE 'UTC'");
        schema.execute(
            "SET LOCAL search_path TO " + DatasetSchema.quote(schema.name()) + ", public");
        if (dataset.beforeExport().isPresent()) {
          schema.execute(dataset.beforeExport().get());
        }
        writeTables(dataset, directory);
      } finally {
        connection.rollback();
        connection.setAutoCommit(autoCommit);
      }
    } catch (SQLException | IOException e) {
      throw new DatasetException("Cannot export the dataset: " + e.getMessage(), e);
    }
  }

  private void writeTables(Dataset dataset, Path directory) throws SQLException, IOException {
    Files.createDirectories(directory);
    try (var files = Files.list(directory)) {
      for (Path file : files.filter(f -> f.toString().endsWith(Dataset.CSV)).toList()) {
        Files.delete(file);
      }
    }
    long shiftDays = shiftDays();
    for (String table : schema.tables()) {
      if (dataset.excludedTables().contains(table) || schema.isEmpty(table)) {
        continue;
      }
      try (OutputStream output = Files.newOutputStream(directory.resolve(table + Dataset.CSV))) {
        schema
            .connection()
            .unwrap(PGConnection.class)
            .getCopyAPI()
            .copyOut(
                "COPY (%s) TO STDOUT (FORMAT csv, HEADER true, ENCODING 'UTF8')"
                    .formatted(select(table, shiftDays)),
                output);
      }
    }
  }

  private String select(String table, long shiftDays) throws SQLException {
    List<DatasetSchema.Column> columns = schema.columns(table);
    String values =
        columns.stream()
            .map(
                column -> {
                  String name = DatasetSchema.quote(column.name());
                  return column.isTimestamp() && shiftDays != 0
                      ? "%s - INTERVAL '%d hours' AS %s".formatted(name, shiftDays * 24, name)
                      : name;
                })
            .collect(Collectors.joining(", "));
    List<DatasetSchema.Column> key =
        columns.stream().filter(DatasetSchema.Column::primaryKey).toList();
    String order =
        (key.isEmpty() ? columns : key)
            .stream()
                .map(
                    column ->
                        "t.%s::text COLLATE \"C\"".formatted(DatasetSchema.quote(column.name())))
                .collect(Collectors.joining(", "));
    return "SELECT %s FROM %s t ORDER BY %s".formatted(values, schema.qualified(table), order);
  }

  private long shiftDays() throws SQLException {
    var shift = new AtomicLong();
    schema.query(
        "SELECT obj_description(to_regclass(?), 'pg_class')",
        row -> {
          String comment = row.getString(1);
          if (comment != null && comment.startsWith(DatasetLoader.SHIFT_COMMENT)) {
            shift.set(Long.parseLong(comment.substring(DatasetLoader.SHIFT_COMMENT.length())));
          }
        },
        schema.qualified("databasechangelog"));
    return shift.get();
  }
}
