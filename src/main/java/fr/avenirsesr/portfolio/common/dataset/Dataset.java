package fr.avenirsesr.portfolio.common.dataset;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Demo data of a service, versioned next to its code:
 *
 * <pre>
 * dataset/
 *   dataset.properties   reference-date, exclude-tables
 *   changelogs.txt       Liquibase changelogs already applied to the data
 *   before-export.sql    optional, run (then rolled back) before an export
 *   tables/&lt;table&gt;.csv   one file per table
 * </pre>
 *
 * @param referenceDate day the timestamps of the files are relative to
 * @param excludedTables tables never exported
 * @param changelogs logical paths of the changelogs the files are up to date with
 * @param beforeExport SQL script run before an export
 * @param tables content of each table
 */
public record Dataset(
    LocalDate referenceDate,
    Set<String> excludedTables,
    List<String> changelogs,
    Optional<String> beforeExport,
    Map<String, Resource> tables) {

  public static final String CLASSPATH_LOCATION = "dataset/";

  static final String PROPERTIES = "dataset.properties";
  static final String CHANGELOGS = "changelogs.txt";
  static final String BEFORE_EXPORT = "before-export.sql";
  static final String TABLES = "tables/";
  static final String CSV = ".csv";

  /** The dataset shipped with the service, empty when it has none. */
  public static Optional<Dataset> fromClasspath() {
    var resolver = new PathMatchingResourcePatternResolver();
    String root = "classpath:" + CLASSPATH_LOCATION;
    if (!resolver.getResource(root + PROPERTIES).exists()) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          read(
              resolver.getResource(root + PROPERTIES),
              resolver.getResource(root + CHANGELOGS),
              resolver.getResource(root + BEFORE_EXPORT),
              tableFiles(resolver)));
    } catch (IOException e) {
      throw new DatasetException("Cannot read the dataset of the classpath", e);
    }
  }

  /** No directory at all in a dataset that was never exported. */
  private static Resource[] tableFiles(PathMatchingResourcePatternResolver resolver)
      throws IOException {
    try {
      return resolver.getResources("classpath:" + CLASSPATH_LOCATION + TABLES + "*" + CSV);
    } catch (FileNotFoundException e) {
      return new Resource[0];
    }
  }

  public static Dataset fromDirectory(Path directory) {
    Path tables = directory.resolve(TABLES);
    try {
      Resource[] files = {};
      if (Files.isDirectory(tables)) {
        try (var paths = Files.list(tables)) {
          files =
              paths
                  .filter(path -> path.toString().endsWith(CSV))
                  .map(FileSystemResource::new)
                  .toArray(Resource[]::new);
        }
      }
      return read(
          new FileSystemResource(directory.resolve(PROPERTIES)),
          new FileSystemResource(directory.resolve(CHANGELOGS)),
          new FileSystemResource(directory.resolve(BEFORE_EXPORT)),
          files);
    } catch (IOException e) {
      throw new DatasetException("Cannot read the dataset of " + directory, e);
    }
  }

  private static Dataset read(
      Resource properties, Resource changelogs, Resource beforeExport, Resource[] tables)
      throws IOException {
    var values = new Properties();
    try (InputStream input = properties.getInputStream()) {
      values.load(input);
    }
    String referenceDate = values.getProperty("reference-date");
    if (referenceDate == null) {
      throw new DatasetException("Missing reference-date in " + properties.getDescription());
    }
    return new Dataset(
        LocalDate.parse(referenceDate.trim()),
        Arrays.stream(values.getProperty("exclude-tables", "").split(","))
            .map(String::trim)
            .filter(table -> !table.isEmpty())
            .collect(Collectors.toUnmodifiableSet()),
        changelogs.exists()
            ? text(changelogs).lines().map(String::trim).filter(l -> !l.isEmpty()).toList()
            : List.of(),
        beforeExport.exists() ? Optional.of(text(beforeExport)) : Optional.empty(),
        Arrays.stream(tables)
            .collect(
                Collectors.toMap(
                    Dataset::tableName, resource -> resource, (a, b) -> a, TreeMap::new)));
  }

  private static String tableName(Resource resource) {
    String fileName = resource.getFilename();
    return fileName.substring(0, fileName.length() - CSV.length());
  }

  private static String text(Resource resource) throws IOException {
    return resource.getContentAsString(StandardCharsets.UTF_8);
  }
}
