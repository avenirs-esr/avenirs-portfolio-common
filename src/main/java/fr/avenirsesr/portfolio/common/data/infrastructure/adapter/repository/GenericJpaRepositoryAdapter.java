package fr.avenirsesr.portfolio.common.data.infrastructure.adapter.repository;

import fr.avenirsesr.portfolio.common.data.domain.FetchGraph;
import fr.avenirsesr.portfolio.common.data.domain.model.AvenirsBaseModel;
import fr.avenirsesr.portfolio.common.data.domain.model.PageInfo;
import fr.avenirsesr.portfolio.common.data.domain.model.PagedResult;
import fr.avenirsesr.portfolio.common.data.domain.port.output.repository.GenericRepositoryPort;
import fr.avenirsesr.portfolio.common.data.infrastructure.adapter.EntityGrapher;
import fr.avenirsesr.portfolio.common.data.infrastructure.adapter.mapper.Mapper;
import fr.avenirsesr.portfolio.common.data.infrastructure.adapter.model.AvenirsBaseEntity;
import jakarta.annotation.Nullable;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.ManagedType;
import jakarta.persistence.metamodel.PluralAttribute;
import jakarta.persistence.metamodel.SingularAttribute;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.hibernate.Hibernate;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.engine.spi.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.DeleteSpecification;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.query.QueryUtils;

/**
 * Base adapter of the JPA repositories.
 *
 * <p><b>Fetch graphs.</b> Every read accepts a {@link FetchGraph} telling which relations to load
 * with the entities. The relations are loaded in a fixed number of queries, whatever the number of
 * entities:
 *
 * <ul>
 *   <li>one query for the entities and their single-valued relations ({@code @ManyToOne}, {@code
 *       OneToOne}, at any depth), joined: pagination is done by the database;
 *   <li>one query per collection ({@code OneToMany}, {@code ManyToMany}, {@code ElementCollection})
 *       on the ids of the entities, so that several collections never multiply each other's rows
 *       (nor raise a {@code MultipleBagFetchException}).
 * </ul>
 *
 * <p>The reads without a graph use {@link #defaultFetchGraph()}: an adapter whose mapper reads
 * relations declares there everything that {@link Mapper#toDomain(Object)} reads, so that mapping
 * never triggers a lazy loading. An adapter that does not declare one keeps the plain Spring Data
 * reads.
 */
public abstract class GenericJpaRepositoryAdapter<
        D extends AvenirsBaseModel, E extends AvenirsBaseEntity>
    implements GenericRepositoryPort<D> {
  private static final String FETCH_GRAPH_HINT = "jakarta.persistence.fetchgraph";
  private static final int IN_CLAUSE_CHUNK_SIZE = 500;

  protected final JpaRepository<E, UUID> jpaRepository;
  protected final JpaSpecificationExecutor<E> jpaSpecificationExecutor;
  protected final Class<E> entityClass;
  private final Mapper<E, D> mapper;
  @PersistenceContext private EntityManager em;

  protected GenericJpaRepositoryAdapter(
      JpaRepository<E, UUID> jpaRepository,
      JpaSpecificationExecutor<E> jpaSpecificationExecutor,
      Class<E> entityClass,
      Mapper<E, D> mapper) {
    this.jpaRepository = jpaRepository;
    this.jpaSpecificationExecutor = jpaSpecificationExecutor;
    this.entityClass = entityClass;
    this.mapper = mapper;
  }

  /**
   * The relations that {@link Mapper#toDomain(Object)} reads, loaded with the entities by every
   * read that is not given a graph. {@code null} (the default) keeps the plain Spring Data reads,
   * which load the relations according to their mapping, lazily or not.
   *
   * @return the graph of the full mapping, or {@code null}
   */
  @Nullable
  protected FetchGraph defaultFetchGraph() {
    return null;
  }

  // ── save / remove ───────────────────────────────────────────────────

  @Override
  public D save(D domain) {
    return mapper.toDomain(jpaRepository.save(mapper.fromDomain(domain)));
  }

  @Override
  public List<D> saveAll(List<D> domains) {
    return jpaRepository.saveAll(domains.stream().map(mapper::fromDomain).toList()).stream()
        .map(mapper::toDomain)
        .toList();
  }

  public void saveAllEntities(List<E> entities) {
    if (entities != null && !entities.isEmpty()) {
      jpaRepository.saveAll(entities);
    }
  }

  /**
   * Deletes the entity by its id: unlike {@code delete(entity)}, it does not merge a detached copy
   * first, which would load its collections only to delete them.
   */
  @Override
  public void removeFromDatabase(D domain) {
    if (domain.getId() != null) {
      jpaRepository.deleteById(domain.getId());
    }
  }

  @Override
  public void removeAllFromDatabase(List<D> domains) {
    jpaRepository.deleteAllById(
        domains.stream().map(AvenirsBaseModel::getId).filter(Objects::nonNull).toList());
  }

  protected void removeAllFromDatabase(DeleteSpecification<E> specification) {
    jpaSpecificationExecutor.delete(specification);
  }

  // ── find by id ──────────────────────────────────────────────────────

  @Override
  public Optional<D> findById(UUID id) {
    var graph = defaultFetchGraph();
    if (graph == null) {
      return jpaRepository.findById(id).map(mapper::toDomain);
    }
    return findById(id, graph, mapper::toDomain);
  }

  @Override
  public Optional<D> findById(UUID id, FetchGraph fetchGraph) {
    return findById(id, fetchGraph, mapWith(fetchGraph));
  }

  /**
   * Like {@link EntityManager#find}, serves the entity from the persistence context when it holds
   * it already, provided that every relation of the graph is loaded too; queries it otherwise.
   */
  private Optional<D> findById(UUID id, FetchGraph fetchGraph, Function<E, D> toDomain) {
    var managed = findManaged(id);
    if (managed != null && isLoaded(managed, fetchGraph)) {
      return Optional.of(toDomain.apply(managed));
    }
    return findFirst(hasId(id), Sort.unsorted(), fetchGraph, toDomain);
  }

  @Override
  public List<D> findAllById(List<UUID> ids) {
    var graph = defaultFetchGraph();
    if (graph == null) {
      return jpaRepository.findAllById(ids).stream().map(mapper::toDomain).toList();
    }
    return findAllById(ids, Specification.unrestricted(), graph, mapper::toDomain);
  }

  protected List<D> findAllById(List<UUID> ids, FetchGraph fetchGraph) {
    return findAllById(ids, Specification.unrestricted(), fetchGraph);
  }

  protected List<D> findAllById(List<UUID> ids, Specification<E> specification) {
    return findAllById(ids, specification, defaultFetchGraph(), mapper::toDomain);
  }

  protected List<D> findAllById(
      List<UUID> ids, Specification<E> specification, FetchGraph fetchGraph) {
    return findAllById(ids, specification, fetchGraph, mapWith(fetchGraph));
  }

  private List<D> findAllById(
      List<UUID> ids,
      Specification<E> specification,
      @Nullable FetchGraph fetchGraph,
      Function<E, D> toDomain) {
    if (ids == null || ids.isEmpty()) {
      return List.of();
    }
    var entities = new ArrayList<E>();
    for (var chunk : chunks(List.copyOf(ids))) {
      entities.addAll(
          load(
              GenericJpaRepositoryAdapter.<E>hasIdIn(chunk).and(specification),
              Sort.unsorted(),
              null,
              fetchGraph));
    }
    return entities.stream().map(toDomain).toList();
  }

  // ── find by specification ───────────────────────────────────────────

  @Override
  public List<D> findAll() {
    var graph = defaultFetchGraph();
    if (graph == null) {
      return jpaRepository.findAll().stream().map(mapper::toDomain).toList();
    }
    return findAll(Specification.unrestricted(), Sort.unsorted(), graph, mapper::toDomain);
  }

  protected List<D> findAll(Specification<E> specification) {
    return findAll(specification, Sort.unsorted());
  }

  protected List<D> findAll(Specification<E> specification, Sort sort) {
    var graph = defaultFetchGraph();
    if (graph == null) {
      return jpaSpecificationExecutor.findAll(specification, sort).stream()
          .map(mapper::toDomain)
          .toList();
    }
    return findAll(specification, sort, graph, mapper::toDomain);
  }

  protected List<D> findAll(Specification<E> specification, FetchGraph fetchGraph) {
    return findAll(specification, Sort.unsorted(), fetchGraph);
  }

  protected List<D> findAll(Specification<E> specification, Sort sort, FetchGraph fetchGraph) {
    return findAll(specification, sort, fetchGraph, mapWith(fetchGraph));
  }

  private List<D> findAll(
      Specification<E> specification, Sort sort, FetchGraph fetchGraph, Function<E, D> toDomain) {
    return load(specification, sort, null, fetchGraph).stream().map(toDomain).toList();
  }

  /** The entity matching the specification, expected to be unique. */
  protected Optional<D> findOne(Specification<E> specification) {
    return findFirst(specification, Sort.unsorted());
  }

  /** The entity matching the specification, expected to be unique. */
  protected Optional<D> findOne(Specification<E> specification, FetchGraph fetchGraph) {
    return findFirst(specification, Sort.unsorted(), fetchGraph);
  }

  /** The first entity matching the specification in the given order. */
  protected Optional<D> findFirst(Specification<E> specification, Sort sort) {
    return findFirst(specification, sort, defaultFetchGraph(), mapper::toDomain);
  }

  /** The first entity matching the specification in the given order. */
  protected Optional<D> findFirst(
      Specification<E> specification, Sort sort, FetchGraph fetchGraph) {
    return findFirst(specification, sort, fetchGraph, mapWith(fetchGraph));
  }

  private Optional<D> findFirst(
      Specification<E> specification,
      Sort sort,
      @Nullable FetchGraph fetchGraph,
      Function<E, D> toDomain) {
    return load(specification, sort, PageRequest.of(0, 1), fetchGraph).stream()
        .findFirst()
        .map(toDomain);
  }

  // ── pagination ──────────────────────────────────────────────────────

  protected PagedResult<D> toPagedResult(Page<E> page) {
    var content = page.getContent().stream().map(mapper::toDomain).toList();

    return new PagedResult<>(
        content,
        new PageInfo(
            page.getPageable().getPageNumber(),
            page.getPageable().getPageSize(),
            page.getTotalElements()));
  }

  protected PagedResult<D> findAll(Specification<E> specification, PageRequest pageRequest) {
    var graph = defaultFetchGraph();
    if (graph == null) {
      return toPagedResult(jpaSpecificationExecutor.findAll(specification, pageRequest));
    }
    return findAll(specification, pageRequest, graph, mapper::toDomain);
  }

  protected PagedResult<D> findAll(
      Specification<E> specification, PageRequest pageRequest, FetchGraph fetchGraph) {
    return findAll(specification, pageRequest, fetchGraph, mapWith(fetchGraph));
  }

  private PagedResult<D> findAll(
      Specification<E> specification,
      PageRequest pageRequest,
      FetchGraph fetchGraph,
      Function<E, D> toDomain) {
    var content =
        load(specification, pageRequest.getSort(), pageRequest, fetchGraph).stream()
            .map(toDomain)
            .toList();

    long total =
        content.size() < pageRequest.getPageSize()
                && (pageRequest.getOffset() == 0 || !content.isEmpty())
            ? pageRequest.getOffset() + content.size()
            : count(specification);

    return new PagedResult<>(
        content, new PageInfo(pageRequest.getPageNumber(), pageRequest.getPageSize(), total));
  }

  // ── loading ─────────────────────────────────────────────────────────

  /**
   * Loads the entities matching the specification with the relations of the graph: one query for
   * the entities and their single-valued relations, then one query per collection.
   *
   * @param specification the filter
   * @param sort the order of the entities
   * @param pageable the page to load, or {@code null} for all the entities
   * @param fetchGraph the relations to load with the entities, or {@code null} to load them
   *     according to their mapping
   * @return the managed entities, in the requested order
   */
  protected List<E> load(
      Specification<E> specification,
      Sort sort,
      @Nullable Pageable pageable,
      @Nullable FetchGraph fetchGraph) {
    var plan =
        fetchGraph == null
            ? null
            : FetchPlan.of(fetchGraph, em.getMetamodel().managedType(entityClass));

    var cb = em.getCriteriaBuilder();
    var cq = cb.createQuery(entityClass);
    var root = cq.from(entityClass);

    Predicate predicate = specification.toPredicate(root, cq, cb);
    if (predicate != null) {
      cq.where(predicate);
    }
    if (sort.isSorted()) {
      // Same ordering as Spring Data: optional relations are left-joined
      cq.orderBy(QueryUtils.toOrders(sort, root, cb));
    }
    cq.select(root);

    var query = em.createQuery(cq);
    if (plan != null) {
      query.setHint(FETCH_GRAPH_HINT, EntityGrapher.from(plan.joined(), entityClass, em).build());
    }
    if (pageable != null && pageable.isPaged()) {
      query.setFirstResult((int) pageable.getOffset());
      query.setMaxResults(pageable.getPageSize());
    }
    List<E> entities = query.getResultList();

    if (plan != null && !entities.isEmpty()) {
      plan.collections().forEach(collection -> loadCollection(entities, collection));
    }
    return entities;
  }

  /**
   * Loads a collection of already loaded entities, with a query on their ids. The query returns the
   * same managed instances, whose collection gets initialized; when the persistence context is not
   * shared between the two queries (no transaction nor open session), the loaded value is copied.
   */
  private void loadCollection(List<E> entities, FetchPlan.CollectionLoad collection) {
    Map<UUID, E> byId = new LinkedHashMap<>();
    entities.stream()
        // already loaded, e.g. by a previous read of the same request
        .filter(entity -> !isLoaded(entity, collection.graph()))
        .forEach(entity -> byId.putIfAbsent(entity.getId(), entity));

    for (var chunk : chunks(List.copyOf(byId.keySet()))) {
      var cb = em.getCriteriaBuilder();
      var cq = cb.createQuery(entityClass);
      var root = cq.from(entityClass);
      cq.select(root).where(root.get("id").in(chunk));

      var query = em.createQuery(cq);
      query.setHint(
          FETCH_GRAPH_HINT, EntityGrapher.from(collection.graph(), entityClass, em).build());

      for (E loaded : query.getResultList()) {
        E entity = byId.get(loaded.getId());
        if (entity != null && entity != loaded) {
          copy(collection.rootAttribute(), loaded, entity);
        }
      }
    }
  }

  /** The entity with this id if the persistence context holds it, without querying the database. */
  @Nullable
  private E findManaged(UUID id) {
    try {
      var session = em.unwrap(SharedSessionContractImplementor.class);
      var persister = session.getFactory().getMappingMetamodel().getEntityDescriptor(entityClass);
      var persistenceContext = session.getPersistenceContextInternal();
      Object entity = persistenceContext.getEntity(session.generateEntityKey(id, persister));
      if (!entityClass.isInstance(entity)) {
        return null;
      }
      var entry = persistenceContext.getEntry(entity);
      return entry != null && entry.getStatus() == Status.MANAGED ? entityClass.cast(entity) : null;
    } catch (RuntimeException e) {
      // no persistence context bound to the thread: nothing is managed
      return null;
    }
  }

  /** Tells whether every relation of the graph is loaded, so that reading it runs no query. */
  private boolean isLoaded(Object entity, FetchGraph fetchGraph) {
    var persistenceUnitUtil = em.getEntityManagerFactory().getPersistenceUnitUtil();
    for (var entry : fetchGraph.children().entrySet()) {
      if (!persistenceUnitUtil.isLoaded(entity, entry.getKey())) {
        return false;
      }
      if (entry.getValue().isEmpty()) {
        continue;
      }
      Object value = read(entity, entry.getKey());
      if (value instanceof Collection<?> elements) {
        for (Object element : elements) {
          if (!isLoaded(element, entry.getValue())) {
            return false;
          }
        }
      } else if (value != null && !isLoaded(value, entry.getValue())) {
        return false;
      }
    }
    return true;
  }

  private Object read(Object entity, String attributeName) {
    Object target = Hibernate.unproxy(entity);
    var attribute = em.getMetamodel().managedType(target.getClass()).getAttribute(attributeName);
    if (!(attribute.getJavaMember() instanceof Field field)) {
      throw new IllegalStateException("Cannot read the attribute " + attributeName);
    }
    try {
      field.setAccessible(true);
      return field.get(target);
    } catch (IllegalAccessException e) {
      throw new IllegalStateException("Cannot read the attribute " + attributeName, e);
    }
  }

  private static void copy(Attribute<?, ?> attribute, Object source, Object target) {
    if (!(attribute.getJavaMember() instanceof Field field)) {
      return;
    }
    try {
      field.setAccessible(true);
      field.set(target, field.get(source));
    } catch (IllegalAccessException e) {
      throw new IllegalStateException("Cannot copy the loaded " + attribute.getName(), e);
    }
  }

  /**
   * The ids of the entities matching the specification, without loading the entities.
   *
   * @param specification the filter
   * @return the ids
   */
  protected List<UUID> findIds(Specification<E> specification) {
    var cb = em.getCriteriaBuilder();
    var cq = cb.createQuery(UUID.class);
    var root = cq.from(entityClass);

    Predicate predicate = specification.toPredicate(root, cq, cb);
    if (predicate != null) {
      cq.where(predicate);
    }
    cq.select(root.get("id"));

    return em.createQuery(cq).getResultList();
  }

  private long count(Specification<E> specification) {
    var cb = em.getCriteriaBuilder();
    var cq = cb.createQuery(Long.class);
    var root = cq.from(entityClass);

    Predicate predicate = specification.toPredicate(root, cq, cb);
    if (predicate != null) {
      cq.where(predicate);
    }

    cq.select(cb.countDistinct(root));

    return em.createQuery(cq).getSingleResult();
  }

  private Function<E, D> mapWith(FetchGraph fetchGraph) {
    return entity -> mapper.toDomain(entity, fetchGraph);
  }

  private static <E> Specification<E> hasId(UUID id) {
    return (root, query, cb) -> cb.equal(root.get("id"), id);
  }

  private static <E> Specification<E> hasIdIn(List<UUID> ids) {
    return (root, query, cb) -> root.get("id").in(ids);
  }

  private static List<List<UUID>> chunks(List<UUID> ids) {
    var chunks = new ArrayList<List<UUID>>();
    for (int i = 0; i < ids.size(); i += IN_CLAUSE_CHUNK_SIZE) {
      chunks.add(ids.subList(i, Math.min(ids.size(), i + IN_CLAUSE_CHUNK_SIZE)));
    }
    return chunks;
  }

  /**
   * A {@link FetchGraph} split for loading: the single-valued relations, joined in the main query,
   * and the collections, each loaded by its own query.
   */
  record FetchPlan(FetchGraph joined, List<CollectionLoad> collections) {

    /**
     * A collection to load with its own query.
     *
     * @param rootAttribute the attribute of the root entity that leads to the collection
     * @param graph the graph of that query: the path to the collection and its sub-graph
     */
    record CollectionLoad(Attribute<?, ?> rootAttribute, FetchGraph graph) {}

    static FetchPlan of(FetchGraph graph, ManagedType<?> rootType) {
      var plan = new FetchPlan(FetchGraph.init(), new ArrayList<>());
      plan.split(graph.root(), rootType, "", null);
      return plan;
    }

    private void split(
        FetchGraph node, ManagedType<?> type, String prefix, Attribute<?, ?> rootAttribute) {
      for (var entry : node.children().entrySet()) {
        var attribute = type.getAttribute(entry.getKey());
        var path = prefix + entry.getKey();
        var first = rootAttribute != null ? rootAttribute : attribute;

        if (attribute.isCollection()) {
          var collection = FetchGraph.of(path);
          leafPaths(entry.getValue(), path + ".").forEach(collection::with);
          collections.add(new CollectionLoad(first, collection));
          continue;
        }

        joined.with(path);
        if (!entry.getValue().isEmpty()) {
          split(entry.getValue(), targetType(attribute), path + ".", first);
        }
      }
    }

    private static ManagedType<?> targetType(Attribute<?, ?> attribute) {
      var type =
          attribute instanceof PluralAttribute<?, ?, ?> plural
              ? plural.getElementType()
              : ((SingularAttribute<?, ?>) attribute).getType();
      if (type instanceof ManagedType<?> managed) {
        return managed;
      }
      throw new IllegalArgumentException(
          "Attribute " + attribute.getName() + " has no relation to fetch");
    }

    private static List<String> leafPaths(FetchGraph node, String prefix) {
      var paths = new ArrayList<String>();
      for (var entry : node.children().entrySet()) {
        var path = prefix + entry.getKey();
        if (entry.getValue().isEmpty()) {
          paths.add(path);
        } else {
          paths.addAll(leafPaths(entry.getValue(), path + "."));
        }
      }
      return paths;
    }
  }
}
