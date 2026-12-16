package fr.avenirsesr.portfolio.common.data.infrastructure.adapter.mapper;

import fr.avenirsesr.portfolio.common.data.domain.FetchGraph;
import fr.avenirsesr.portfolio.common.data.infrastructure.adapter.EntityGrapher;

public interface Mapper<E, D> {
  E fromDomain(D domain);

  /**
   * Maps the entity with all its relations. Every relation it reads must have been loaded with the
   * entity (see {@code GenericJpaRepositoryAdapter#defaultFetchGraph()}), otherwise each one is
   * lazily loaded, one query at a time.
   */
  D toDomain(E entity);

  /**
   * Maps the entity with only the relations of {@code graph}: the other relations are left empty,
   * so that mapping never triggers a lazy loading. Mappers of entities that have relations override
   * it; the default maps everything.
   *
   * @param entity the entity, loaded with {@code graph}
   * @param graph the relations loaded with the entity
   */
  default D toDomain(E entity, FetchGraph graph) {
    return toDomain(entity);
  }

  /**
   * @deprecated override {@link #toDomain(Object, FetchGraph)} instead
   */
  @Deprecated(since = "1.6.0")
  default D toDomain(E entity, EntityGrapher<?> graph) {
    return toDomain(entity, graph.fetchGraph());
  }
}
