package fr.avenirsesr.portfolio.common.data.infrastructure.adapter.repository;

import static org.assertj.core.api.Assertions.assertThat;

import fr.avenirsesr.portfolio.common.data.domain.FetchGraph;
import fr.avenirsesr.portfolio.common.data.domain.model.AvenirsBaseModel;
import fr.avenirsesr.portfolio.common.data.infrastructure.adapter.EntityGrapher;
import fr.avenirsesr.portfolio.common.data.infrastructure.adapter.mapper.Mapper;
import fr.avenirsesr.portfolio.common.data.infrastructure.adapter.model.AvenirsBaseEntity;
import jakarta.persistence.AttributeNode;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Loads entities from an in-memory database with fetch graphs, and counts the queries: the
 * relations of the graph are loaded with a fixed number of queries, the others are left unloaded,
 * and mapping triggers no lazy loading.
 */
class GenericJpaRepositoryAdapterFetchGraphTest {
  private static final FetchGraph FULL =
      FetchGraph.of("country", "author.country", "tags", "reviews", "coAuthors.country");

  private static SessionFactory sessionFactory;
  private EntityManager em;
  private Statistics statistics;
  private BookRepository repository;

  @BeforeAll
  static void createDatabase() {
    sessionFactory =
        new Configuration()
            .addAnnotatedClass(CountryEntity.class)
            .addAnnotatedClass(AuthorEntity.class)
            .addAnnotatedClass(BookEntity.class)
            .setProperty("hibernate.connection.url", "jdbc:h2:mem:fetch-graph;DB_CLOSE_DELAY=-1")
            .setProperty("hibernate.connection.username", "sa")
            .setProperty("hibernate.hbm2ddl.auto", "create-drop")
            .setProperty("hibernate.generate_statistics", "true")
            .buildSessionFactory();
  }

  @AfterAll
  static void dropDatabase() {
    sessionFactory.close();
  }

  @BeforeEach
  void insertBooks() {
    em = sessionFactory.createEntityManager();
    em.getTransaction().begin();

    var france = persist(new CountryEntity(), "France");
    var italy = persist(new CountryEntity(), "Italy");
    var hugo = persist(new AuthorEntity(), "Hugo");
    hugo.setCountry(france);
    var eco = persist(new AuthorEntity(), "Eco");
    eco.setCountry(italy);

    for (int i = 0; i < 5; i++) {
      var book = persist(new BookEntity(), "Book " + i);
      book.setCountry(i % 2 == 0 ? france : italy);
      book.setAuthor(i % 2 == 0 ? hugo : eco);
      book.getTags().addAll(List.of("tag-a-" + i, "tag-b-" + i, "tag-c-" + i));
      book.getReviews().addAll(List.of("review-a-" + i, "review-b-" + i));
      book.getCoAuthors().addAll(List.of(hugo, eco));
    }
    em.flush();
    em.clear();

    repository = new BookRepository();
    ReflectionTestUtils.setField(repository, "em", em);
    statistics = sessionFactory.getStatistics();
    statistics.clear();
  }

  @AfterEach
  void rollback() {
    em.getTransaction().rollback();
    em.close();
  }

  @Test
  void loads_several_collections_without_multiplying_their_rows() {
    var books = repository.findAll(Specification.unrestricted(), Sort.by("name"), FULL);

    // one query for the books and their single-valued relations, one per collection
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
    assertThat(books).hasSize(5);
    assertThat(books.getFirst().tags()).containsExactly("tag-a-0", "tag-b-0", "tag-c-0");
    assertThat(books.getFirst().reviews()).containsExactly("review-a-0", "review-b-0");
    assertThat(books.getFirst().coAuthors()).containsExactly("Hugo (France)", "Eco (Italy)");
    assertThat(books.getFirst().author()).isEqualTo("Hugo (France)");
    assertThat(books.getFirst().country()).isEqualTo("France");
    assertThat(statistics.getEntityFetchCount()).isZero();
    assertThat(statistics.getCollectionFetchCount()).isZero();
  }

  @Test
  void paginates_in_the_database_with_collections_in_the_graph() {
    var page =
        repository.findAll(
            Specification.unrestricted(), PageRequest.of(1, 2, Sort.by("name")), FULL);

    assertThat(page.content()).extracting(Book::title).containsExactly("Book 2", "Book 3");
    assertThat(page.content().getFirst().tags()).hasSize(3);
    assertThat(page.pageInfo().totalElements()).isEqualTo(5);
    // the page, one query per collection, the count
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(5);
  }

  @Test
  void skips_the_count_query_when_the_page_is_not_full() {
    var page =
        repository.findAll(
            Specification.unrestricted(),
            PageRequest.of(0, 10, Sort.by("name")),
            FetchGraph.init());

    assertThat(page.pageInfo().totalElements()).isEqualTo(5);
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
  }

  @Test
  void leaves_the_relations_out_of_the_graph_unloaded() {
    var entities =
        repository.load(
            Specification.unrestricted(), Sort.by("name"), null, FetchGraph.of("author"));

    assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    var book = entities.getFirst();
    assertThat(Hibernate.isInitialized(book.getAuthor())).isTrue();
    assertThat(Hibernate.isInitialized(book.getAuthor().getCountry())).isFalse();
    assertThat(Hibernate.isInitialized(book.getCountry())).isFalse();
    assertThat(Hibernate.isInitialized(book.getTags())).isFalse();
  }

  @Test
  void reads_without_a_graph_use_the_default_graph() {
    var id =
        repository
            .findAll(Specification.unrestricted(), Sort.by("name"), FetchGraph.init())
            .getFirst()
            .getId();
    em.clear();
    statistics.clear();

    var book = repository.findById(id).orElseThrow();

    assertThat(book.coAuthors()).hasSize(2);
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
    assertThat(statistics.getEntityFetchCount()).isZero();
    assertThat(statistics.getCollectionFetchCount()).isZero();
  }

  @Test
  void findById_serves_the_managed_entity_when_its_graph_is_loaded() {
    var id =
        repository.findAll(Specification.unrestricted(), Sort.by("name"), FULL).getFirst().getId();
    statistics.clear();

    var book = repository.findById(id).orElseThrow();

    assertThat(book.tags()).hasSize(3);
    assertThat(statistics.getPrepareStatementCount()).isZero();
  }

  @Test
  void findById_queries_the_managed_entity_when_its_graph_is_not_loaded() {
    var id =
        repository
            .findAll(Specification.unrestricted(), Sort.by("name"), FetchGraph.of("author"))
            .getFirst()
            .getId();
    statistics.clear();

    var book = repository.findById(id).orElseThrow();

    assertThat(book.tags()).hasSize(3);
    assertThat(statistics.getEntityFetchCount()).isZero();
    assertThat(statistics.getCollectionFetchCount()).isZero();
  }

  @Test
  void does_not_reload_the_collections_already_loaded() {
    repository.findAll(Specification.unrestricted(), Sort.by("name"), FULL);
    statistics.clear();

    repository.findAll(Specification.unrestricted(), Sort.by("name"), FULL);

    // only the main query: the collections of the managed books are loaded already
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
  }

  @Test
  void maps_only_the_relations_of_the_graph() {
    var book =
        repository
            .findAll(Specification.unrestricted(), Sort.by("name"), FetchGraph.of("author"))
            .getFirst();

    assertThat(book.author()).isEqualTo("Hugo");
    assertThat(book.tags()).isEmpty();
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
  }

  @Test
  void finds_the_ids_without_loading_the_entities() {
    var ids = repository.findIds(Specification.unrestricted());

    assertThat(ids).hasSize(5);
    assertThat(statistics.getEntityLoadCount()).isZero();
  }

  @Test
  void the_entity_graph_keeps_attributes_of_the_same_name_apart() {
    var graph =
        EntityGrapher.from(FetchGraph.of("country", "author.country"), BookEntity.class, em);

    var nodes = graph.build().getAttributeNodes();
    assertThat(nodes)
        .extracting(AttributeNode::getAttributeName)
        .containsExactlyInAnyOrder("country", "author");
    var author =
        nodes.stream().filter(node -> node.getAttributeName().equals("author")).findFirst();
    assertThat(author.orElseThrow().getSubgraphs().values())
        .flatExtracting(subgraph -> subgraph.getAttributeNodes())
        .extracting(node -> ((AttributeNode<?>) node).getAttributeName())
        .containsExactly("country");
    assertThat(graph.fetchGraph()).isEqualTo(FetchGraph.of("country", "author.country"));
  }

  private <T extends NamedEntity> T persist(T entity, String name) {
    entity.setId(UUID.randomUUID());
    entity.setName(name);
    entity.setCreatedAt(Instant.now());
    entity.setUpdatedAt(Instant.now());
    em.persist(entity);
    return entity;
  }

  // ── fixtures ────────────────────────────────────────────────────────

  @Getter
  @Setter
  @jakarta.persistence.MappedSuperclass
  public abstract static class NamedEntity extends AvenirsBaseEntity {
    private String name;
  }

  @Entity
  @Table(name = "fg_country")
  public static class CountryEntity extends NamedEntity {}

  @Getter
  @Setter
  @Entity
  @Table(name = "fg_author")
  public static class AuthorEntity extends NamedEntity {
    @ManyToOne(fetch = FetchType.LAZY)
    private CountryEntity country;
  }

  @Getter
  @Setter
  @Entity
  @Table(name = "fg_book")
  public static class BookEntity extends NamedEntity {
    // eager by default: the fetch graph must still leave it out when not asked
    @ManyToOne private CountryEntity country;

    @ManyToOne(fetch = FetchType.LAZY)
    private AuthorEntity author;

    @ElementCollection
    @CollectionTable(name = "fg_book_tags")
    private List<String> tags = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "fg_book_reviews")
    private List<String> reviews = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "fg_book_co_authors")
    private List<AuthorEntity> coAuthors = new ArrayList<>();

    public String getTitle() {
      return getName();
    }
  }

  static final class Book extends AvenirsBaseModel {
    private final String title;
    private final String country;
    private final String author;
    private final List<String> tags;
    private final List<String> reviews;
    private final List<String> coAuthors;

    Book(
        BookEntity entity,
        String country,
        String author,
        List<String> tags,
        List<String> reviews,
        List<String> coAuthors) {
      super(entity.getId(), entity.getCreatedAt(), entity.getUpdatedAt());
      this.title = entity.getName();
      this.country = country;
      this.author = author;
      this.tags = tags;
      this.reviews = reviews;
      this.coAuthors = coAuthors;
    }

    String title() {
      return title;
    }

    String country() {
      return country;
    }

    String author() {
      return author;
    }

    List<String> tags() {
      return tags;
    }

    List<String> reviews() {
      return reviews;
    }

    List<String> coAuthors() {
      return coAuthors;
    }
  }

  static final class BookMapper implements Mapper<BookEntity, Book> {
    @Override
    public BookEntity fromDomain(Book domain) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Book toDomain(BookEntity entity) {
      return toDomain(entity, FULL);
    }

    @Override
    public Book toDomain(BookEntity entity, FetchGraph graph) {
      return new Book(
          entity,
          graph.has("country") ? entity.getCountry().getName() : null,
          graph.has("author") ? author(entity.getAuthor(), graph.get("author")) : null,
          graph.has("tags") ? List.copyOf(entity.getTags()) : List.of(),
          graph.has("reviews") ? List.copyOf(entity.getReviews()) : List.of(),
          graph.has("coAuthors")
              ? entity.getCoAuthors().stream()
                  .map(author -> author(author, graph.get("coAuthors")))
                  .toList()
              : List.of());
    }

    private static String author(AuthorEntity author, FetchGraph graph) {
      return graph.has("country")
          ? author.getName() + " (" + author.getCountry().getName() + ")"
          : author.getName();
    }
  }

  static final class BookRepository extends GenericJpaRepositoryAdapter<Book, BookEntity> {
    BookRepository() {
      super(null, null, BookEntity.class, new BookMapper());
    }

    @Override
    protected FetchGraph defaultFetchGraph() {
      return FULL;
    }
  }
}
