package fr.avenirsesr.portfolio.common.data.infrastructure.adapter;

import fr.avenirsesr.portfolio.common.data.domain.FetchGraph;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Graph;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Utility class for building JPA {@link EntityGraph EntityGraphs} fluently. Provides a clean API to
 * dynamically define fetch plans and nested subgraphs, allowing precise control over entity
 * relationship loading at runtime.
 *
 * <p>The graph is kept as a tree: an attribute is identified by its path, so two relations with the
 * same name at different levels (e.g. {@code student.user} and {@code activity.author.user}) never
 * collide. A JPA subgraph is only created for an attribute that has children, which allows fetching
 * element collections and basic attributes too.
 *
 * @param <T> the root entity type
 */
public class EntityGrapher<T> {

  private final EntityGraph<T> rootGraph;
  private final Node root;
  private final FetchGraph fetchGraph = FetchGraph.init();
  private Node current;

  private EntityGrapher(Class<T> rootClass, EntityManager em) {
    this.rootGraph = em.createEntityGraph(rootClass);
    this.root = new Node(null, null, rootGraph);
    this.current = root;
  }

  /**
   * Creates a new {@code EntityGrapher} instance for the given root entity class.
   *
   * <p>This method initializes the root {@link EntityGraph} using the provided {@link
   * EntityManager}. It marks the starting point from which the graph will be constructed.
   *
   * @param rootClass the root entity class for which the graph will be created
   * @param em the {@link EntityManager} used to instantiate the underlying {@link EntityGraph}
   * @return a new {@code EntityGrapher} positioned at the root graph
   */
  public static <T> EntityGrapher<T> of(Class<T> rootClass, EntityManager em) {
    return new EntityGrapher<>(rootClass, em);
  }

  /**
   * Builds the JPA {@link EntityGraph} of a {@link FetchGraph}.
   *
   * @param fetchGraph the graph to translate
   * @param rootClass the root entity class
   * @param em the {@link EntityManager} used to instantiate the {@link EntityGraph}
   * @return an {@code EntityGrapher} holding the translated graph
   */
  public static <T> EntityGrapher<T> from(
      FetchGraph fetchGraph, Class<T> rootClass, EntityManager em) {
    var grapher = EntityGrapher.of(rootClass, em);
    grapher.apply(fetchGraph, grapher.root);
    return grapher;
  }

  /**
   * Moves the grapher’s cursor to an existing node within the graph.
   *
   * <p>The node is searched among the children of the current node, then among the children of the
   * root. It must have been added beforehand, otherwise an {@code IllegalArgumentException} is
   * thrown.
   *
   * @param node the name of the attribute node to navigate to
   * @return the {@code EntityGrapher} positioned at the specified node
   * @throws IllegalArgumentException if the node does not exist in the graph
   */
  public EntityGrapher<T> from(String node) {
    var target = current.children.get(node);
    if (target == null) {
      target = root.children.get(node);
    }
    if (target == null) {
      throw new IllegalArgumentException("Node " + node + " does not exists");
    }
    current = target;
    return this;
  }

  /**
   * Adds the specified attribute as a subgraph and moves the grapher’s cursor to it.
   *
   * <p>This both fetches the attribute and creates a new subgraph level for defining deeper
   * relationships.
   *
   * @param attribute the name of the attribute to fetch and add as a subgraph
   * @return the {@code EntityGrapher} positioned at the newly added node
   * @throws IllegalArgumentException if the attribute node already exists at this level
   */
  public EntityGrapher<T> add(String attribute) {
    if (current.children.containsKey(attribute)) {
      throw new IllegalArgumentException("Attribute " + attribute + " already exists");
    }

    fetch(attribute);
    current = current.children.get(attribute);
    return this;
  }

  /**
   * Fetches the specified attribute at the current graph level without moving deeper.
   *
   * @param attribute the name of the attribute to fetch
   * @return the current {@code EntityGrapher} instance
   */
  public EntityGrapher<T> fetch(String attribute) {
    fetchGraph.with(pathOf(current.child(attribute)));
    return this;
  }

  /**
   * Moves the grapher’s cursor back to the root of the graph.
   *
   * @return the {@code EntityGrapher} positioned at the root node
   */
  public EntityGrapher<T> root() {
    current = root;
    return this;
  }

  /**
   * Finalizes the graph construction and returns the built {@link EntityGraph}.
   *
   * <p>This graph can then be passed to a JPA query using {@code
   * query.setHint("jakarta.persistence.fetchgraph", graph)}.
   *
   * @return the fully built {@link EntityGraph}
   */
  public EntityGraph<T> build() {
    return rootGraph;
  }

  /**
   * The fetched attributes, as a {@link FetchGraph}: what mappers should read to know which
   * relations they can map without triggering a lazy loading.
   *
   * @return the {@link FetchGraph} equivalent to this graph
   */
  public FetchGraph fetchGraph() {
    return fetchGraph;
  }

  /**
   * Lists the attributes fetched at the cursor level, then moves the cursor back to the root.
   *
   * @return the attribute names at the cursor level
   * @deprecated read {@link #fetchGraph()} instead, which does not depend on a cursor
   */
  @Deprecated(since = "1.6.0")
  public List<String> attributes() {
    var attributes = List.copyOf(current.children.keySet());
    root();
    return attributes;
  }

  private static String pathOf(Node node) {
    var names = new ArrayList<String>();
    for (var cursor = node; cursor.parent != null; cursor = cursor.parent) {
      names.addFirst(cursor.name);
    }
    return String.join(".", names);
  }

  private void apply(FetchGraph source, Node target) {
    for (var entry : source.children().entrySet()) {
      var child = target.child(entry.getKey());
      fetchGraph.with(pathOf(child));
      apply(entry.getValue(), child);
    }
  }

  private static final class Node {
    private final Node parent;
    private final String name;
    private final Map<String, Node> children = new LinkedHashMap<>();
    private Graph<?> graph;

    private Node(Node parent, String name, Graph<?> graph) {
      this.parent = parent;
      this.name = name;
      this.graph = graph;
    }

    private Node child(String attribute) {
      return children.computeIfAbsent(
          attribute,
          key -> {
            graph().addAttributeNodes(key);
            return new Node(this, key, null);
          });
    }

    /** The JPA graph of this node, created on demand: only nodes that have children need one. */
    private Graph<?> graph() {
      if (graph == null) {
        graph = parent.graph().addSubgraph(name);
      }
      return graph;
    }
  }
}
