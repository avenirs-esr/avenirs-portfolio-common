package fr.avenirsesr.portfolio.common.dataset;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** What the dataset needs to know about the PostgreSQL schema: tables, columns, foreign keys. */
record DatasetSchema(Connection connection, String name) {

  private static final String LIQUIBASE_PREFIX = "databasechangelog";

  record Column(String name, String type, boolean primaryKey) {

    boolean isTimestamp() {
      return type.startsWith("timestamp");
    }

    boolean isText() {
      return type.equals("text") || type.equals("citext") || type.startsWith("character");
    }
  }

  static String quote(String identifier) {
    return '"' + identifier.replace("\"", "\"\"") + '"';
  }

  String qualified(String table) {
    return quote(name) + "." + quote(table);
  }

  /**
   * Every table but the ones of Liquibase, the referenced tables before the ones pointing at them.
   */
  List<String> tables() throws SQLException {
    Map<String, Set<String>> references = new TreeMap<>();
    query(
        """
        SELECT c.relname, r.relname
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        LEFT JOIN pg_constraint k
          ON k.conrelid = c.oid AND k.contype = 'f' AND k.confrelid <> k.conrelid
        LEFT JOIN pg_class r ON r.oid = k.confrelid
        WHERE n.nspname = ? AND c.relkind = 'r'
        """,
        row -> {
          if (!row.getString(1).startsWith(LIQUIBASE_PREFIX)) {
            var targets = references.computeIfAbsent(row.getString(1), key -> new TreeSet<>());
            if (row.getString(2) != null) {
              targets.add(row.getString(2));
            }
          }
        },
        name);

    Set<String> sorted = new LinkedHashSet<>();
    while (sorted.size() < references.size()) {
      List<String> ready =
          references.entrySet().stream()
              .filter(entry -> !sorted.contains(entry.getKey()))
              .filter(entry -> sorted.containsAll(entry.getValue()))
              .map(Map.Entry::getKey)
              .toList();
      if (ready.isEmpty()) {
        throw new DatasetException(
            "Foreign keys form a cycle between tables of the schema " + name + ": " + references);
      }
      sorted.addAll(ready);
    }
    return List.copyOf(sorted);
  }

  /** Primary key first, then alphabetical: the order does not depend on the migrations. */
  List<Column> columns(String table) throws SQLException {
    List<Column> columns = new ArrayList<>();
    query(
        """
        SELECT a.attname, format_type(a.atttypid, NULL), COALESCE(a.attnum = ANY (i.indkey), false)
        FROM pg_attribute a
        LEFT JOIN pg_index i ON i.indrelid = a.attrelid AND i.indisprimary
        WHERE a.attrelid = to_regclass(?) AND a.attnum > 0 AND NOT a.attisdropped
          AND a.attgenerated = ''
        ORDER BY 3 DESC, a.attname COLLATE "C"
        """,
        row -> columns.add(new Column(row.getString(1), row.getString(2), row.getBoolean(3))),
        qualified(table));
    return columns;
  }

  boolean isEmpty(String table) throws SQLException {
    try (var statement = connection.createStatement();
        var row =
            statement.executeQuery("SELECT EXISTS (SELECT 1 FROM " + qualified(table) + ")")) {
      row.next();
      return !row.getBoolean(1);
    }
  }

  void execute(String sql) throws SQLException {
    try (var statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  interface RowConsumer {
    void accept(java.sql.ResultSet row) throws SQLException;
  }

  void query(String sql, RowConsumer consumer, Object... parameters) throws SQLException {
    try (var statement = connection.prepareStatement(sql)) {
      for (int i = 0; i < parameters.length; i++) {
        statement.setObject(i + 1, parameters[i]);
      }
      try (var rows = statement.executeQuery()) {
        while (rows.next()) {
          consumer.accept(rows);
        }
      }
    }
  }
}
