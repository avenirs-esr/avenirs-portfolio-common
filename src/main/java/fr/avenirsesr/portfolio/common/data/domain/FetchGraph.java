package fr.avenirsesr.portfolio.common.data.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Describes, independently of JPA, which relations of an entity must be loaded together with it.
 *
 * <p>A {@code FetchGraph} is a tree of attribute names. It is built either fluently with a cursor
 * ({@link #add(String)}, {@link #fetch(String)}, {@link #from(String)}, {@link #root()}) or, more
 * simply, from dotted paths:
 *
 * <pre>{@code
 * FetchGraph.of("student.user", "activity.author.user", "activity.files")
 * }</pre>
 *
 * <p>Repositories turn it into a JPA entity graph to load everything in a fixed number of queries,
 * and mappers read it ({@link #has(String)}, {@link #get(String)}) to map only what was loaded, so
 * that no lazy loading happens while mapping.
 */
public final class FetchGraph {
  private final FetchGraph rootGraph;
  private final Map<String, FetchGraph> subGraphs = new LinkedHashMap<>();
  private FetchGraph currentGraph;

  private FetchGraph(FetchGraph rootGraph) {
    if (rootGraph == null) {
      rootGraph = this;
    }
    this.rootGraph = rootGraph;
    this.currentGraph = rootGraph;
  }

  /**
   * Creates a new {@code FetchGraph} instance.
   *
   * <p>This method initializes the root {@link FetchGraph}
   *
   * @return a new {@code FetchGraph} positioned at the root graph
   */
  public static FetchGraph init() {
    return new FetchGraph(null);
  }

  /**
   * Creates a graph from dotted attribute paths. Shared prefixes are merged: {@code
   * of("activity.author", "activity.files")} fetches {@code activity} once, with both children.
   *
   * @param paths dotted attribute paths, relative to the root entity
   * @return a new {@code FetchGraph} positioned at the root graph
   */
  public static FetchGraph of(String... paths) {
    return init().with(paths);
  }

  /**
   * Adds dotted attribute paths to this graph, from its root, whatever the cursor position.
   *
   * @param paths dotted attribute paths, relative to the root entity
   * @return this {@code FetchGraph}, positioned at the root graph
   */
  public FetchGraph with(String... paths) {
    for (String path : paths) {
      FetchGraph node = rootGraph;
      for (String attribute : path.split("\\.")) {
        if (attribute.isBlank()) {
          throw new IllegalArgumentException("Invalid fetch path: " + path);
        }
        node = node.subGraphs.computeIfAbsent(attribute, ignored -> new FetchGraph(rootGraph));
      }
    }
    return root();
  }

  /**
   * Adds a graph under a dotted attribute path, from the root of this graph, whatever the cursor
   * position. Lets a graph reuse the graph of a relation:
   *
   * <pre>{@code
   * FetchGraph.init().with("student", studentGraph).with("activity", activityGraph)
   * }</pre>
   *
   * @param path the dotted path of the relation, relative to the root entity
   * @param subGraph the graph of the relation, copied (later changes to it are not reflected)
   * @return this {@code FetchGraph}, positioned at the root graph
   */
  public FetchGraph with(String path, FetchGraph subGraph) {
    with(path);
    FetchGraph node = rootGraph;
    for (String attribute : path.split("\\.")) {
      node = node.subGraphs.get(attribute);
    }
    copy(subGraph, node);
    return root();
  }

  private void copy(FetchGraph source, FetchGraph target) {
    source.subGraphs.forEach(
        (attribute, child) ->
            copy(
                child,
                target.subGraphs.computeIfAbsent(attribute, ignored -> new FetchGraph(rootGraph))));
  }

  /**
   * Adds the specified attribute as a subgraph and moves the grapher’s cursor to it.
   *
   * <p>This both fetches the attribute and creates a new subgraph level for defining deeper
   * relationships.
   *
   * @param attribute the name of the attribute to fetch and add as a subgraph
   * @return the {@code FetchGraph} positioned at the newly added node
   * @throws IllegalArgumentException if the attribute node already exists in the graph
   */
  public FetchGraph add(String attribute) {
    if (currentGraph.subGraphs.containsKey(attribute)) {
      throw new IllegalArgumentException("Attribute " + attribute + " already exists");
    }

    FetchGraph child = new FetchGraph(rootGraph);
    currentGraph.subGraphs.put(attribute, child);
    currentGraph = child;
    return this;
  }

  /**
   * Fetches the specified attribute at the current graph level without moving deeper.
   *
   * <p>This is typically used when the attribute needs to be eagerly loaded but does not require
   * defining additional nested relationships.
   *
   * @param attribute the name of the attribute to fetch
   * @return the current {@code FetchGraph} instance
   */
  public FetchGraph fetch(String attribute) {
    currentGraph.subGraphs.putIfAbsent(attribute, new FetchGraph(rootGraph));
    return this;
  }

  /**
   * Moves the grapher’s cursor to an existing node within the graph. note that you may need to go
   * back to the root
   *
   * <p>This allows continuing the graph definition from a previously added subgraph. The node must
   * have been added beforehand using {@link #add(String)}, otherwise an {@code
   * IllegalArgumentException} will be thrown.
   *
   * @param attribute the name of the attribute node to navigate to
   * @return the {@code FetchGraph} positioned at the specified node
   * @throws IllegalArgumentException if the node does not exist in the graph
   */
  public FetchGraph from(String attribute) {
    if (!currentGraph.subGraphs.containsKey(attribute)) {
      throw new IllegalArgumentException("Node " + attribute + " does not exists");
    }
    currentGraph = currentGraph.subGraphs.get(attribute);
    return this;
  }

  /**
   * Moves the grapher’s cursor back to the root of the graph.
   *
   * <p>Useful when defining multiple top-level branches of the entity graph.
   *
   * @return the {@code FetchGraph} positioned at the root node
   */
  public FetchGraph root() {
    currentGraph = rootGraph;
    return this;
  }

  /**
   * Tells whether the attribute is fetched, at the level of this node (not of the cursor).
   *
   * @param attribute the name of the attribute
   * @return {@code true} if the attribute is part of the graph at this level
   */
  public boolean has(String attribute) {
    return subGraphs.containsKey(attribute);
  }

  /**
   * Returns the sub-graph of an attribute, at the level of this node (not of the cursor), without
   * moving any cursor. Meant for mappers, which pass it down to the mapper of the relation.
   *
   * @param attribute the name of the attribute
   * @return its sub-graph, or an empty graph when the attribute is not fetched
   */
  public FetchGraph get(String attribute) {
    var child = subGraphs.get(attribute);
    return child != null ? child : init();
  }

  /**
   * Tells whether this node fetches nothing.
   *
   * @return {@code true} if no attribute is fetched at this level
   */
  public boolean isEmpty() {
    return subGraphs.isEmpty();
  }

  /**
   * The attributes fetched at the level of this node, with their sub-graphs, in insertion order.
   *
   * @return a read-only view of the children of this node
   */
  public Map<String, FetchGraph> children() {
    return Collections.unmodifiableMap(subGraphs);
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof FetchGraph graph && subGraphs.equals(graph.subGraphs);
  }

  @Override
  public int hashCode() {
    return Objects.hash(subGraphs);
  }

  @Override
  public String toString() {
    if (subGraphs.isEmpty()) {
      return "{}";
    }
    var builder = new StringBuilder("{");
    subGraphs.forEach(
        (attribute, child) -> {
          if (builder.length() > 1) {
            builder.append(", ");
          }
          builder.append(attribute);
          if (!child.isEmpty()) {
            builder.append(child);
          }
        });
    return builder.append('}').toString();
  }
}
