package fr.avenirsesr.portfolio.common.utils;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class SearchPredicates {

  private SearchPredicates() {}

  /**
   * Builds a predicate that searches for all keywords across multiple expressions using
   * LIKE substring matching. This approach handles both short and long words effectively.
   *
   * @param cb the CriteriaBuilder used to construct the predicate
   * @param searchText the search string, split into individual words for matching
   * @param expressions the list of expressions to search against
   * @return a Predicate representing the search condition
   */
  public static Predicate search(
      CriteriaBuilder cb, String searchText, List<Expression<String>> expressions) {
    if (searchText == null || searchText.isBlank() || expressions.isEmpty()) {
      return cb.conjunction();
    }

    Predicate[] keywordPredicates =
        Arrays.stream(searchText.trim().toLowerCase(Locale.ROOT).split("\\s+"))
            .map(word -> searchWord(cb, word, expressions))
            .toArray(Predicate[]::new);

    return cb.and(keywordPredicates);
  }

  private static Predicate searchWord(
      CriteriaBuilder cb, String word, List<Expression<String>> expressions) {
    String escapedWord = escapeLike(word);
    
    return cb.or(
        expressions.stream()
            .map(expression -> cb.like(cb.lower(expression), "%" + escapedWord + "%", '\\'))
            .toArray(Predicate[]::new));
  }

  private static String escapeLike(String input) {
    return input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
