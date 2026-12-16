package fr.avenirsesr.portfolio.common.data.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FetchGraphTest {

  @Test
  void of_merges_the_shared_prefixes_of_the_paths() {
    var graph = FetchGraph.of("activity.author.user", "activity.files", "student");

    assertThat(graph.children()).containsOnlyKeys("activity", "student");
    assertThat(graph.get("activity").children()).containsOnlyKeys("author", "files");
    assertThat(graph.get("activity").get("author").has("user")).isTrue();
    assertThat(graph.get("student").isEmpty()).isTrue();
  }

  @Test
  void of_rejects_an_empty_segment() {
    assertThatThrownBy(() -> FetchGraph.of("activity..author"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void with_adds_a_graph_under_a_relation() {
    var profile = FetchGraph.of("user", "profilePicture");

    var graph = FetchGraph.of("activity").with("student", profile).with("activity.author", profile);

    assertThat(graph)
        .isEqualTo(
            FetchGraph.of(
                "activity.author.user",
                "activity.author.profilePicture",
                "student.user",
                "student.profilePicture"));
  }

  @Test
  void with_copies_the_added_graph() {
    var profile = FetchGraph.of("user");
    var graph = FetchGraph.init().with("student", profile);

    profile.with("coverPicture");

    assertThat(graph.get("student").children()).containsOnlyKeys("user");
  }

  @Test
  void the_cursor_api_builds_the_same_graph_as_the_paths() {
    var graph =
        FetchGraph.init()
            .add("student")
            .fetch("user")
            .root()
            .add("activity")
            .fetch("author")
            .fetch("files");

    assertThat(graph).isEqualTo(FetchGraph.of("student.user", "activity.author", "activity.files"));
  }

  @Test
  void the_same_attribute_name_can_be_fetched_at_several_levels() {
    var graph = FetchGraph.of("user", "student.user", "activity.author.user");

    assertThat(graph.has("user")).isTrue();
    assertThat(graph.get("student").has("user")).isTrue();
    assertThat(graph.get("activity").get("author").has("user")).isTrue();
  }

  @Test
  void get_returns_an_empty_graph_for_an_attribute_not_fetched() {
    var graph = FetchGraph.of("student");

    var missing = graph.get("activity");

    assertThat(missing.isEmpty()).isTrue();
    assertThat(missing.has("author")).isFalse();
  }

  @Test
  void children_cannot_be_modified() {
    var graph = FetchGraph.of("student");

    assertThatThrownBy(() -> graph.children().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void toString_shows_the_tree() {
    assertThat(FetchGraph.of("student.user", "activity.author", "activity.files"))
        .hasToString("{student{user}, activity{author, files}}");
  }
}
