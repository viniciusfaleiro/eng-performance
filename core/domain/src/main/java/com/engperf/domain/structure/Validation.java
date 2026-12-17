package com.engperf.domain.structure;

import java.util.Objects;

/** Small internal helpers for validating structure value objects. */
final class Validation {

  private Validation() {}

  static String text(String value, String field) {
    Objects.requireNonNull(value, field + " must not be null");
    String trimmed = value.strip();
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
    return trimmed;
  }

  /**
   * Like {@link #optional}, and collapses every run of whitespace (line breaks and tabs included)
   * into one space. For rules compared against names coming from Azure DevOps: "Deploy to \n PRD"
   * pasted from a page must mean "Deploy to PRD", or the rule never matches.
   */
  static String singleSpaced(String value) {
    String trimmed = optional(value);
    return trimmed == null ? null : trimmed.replaceAll("\\s+", " ");
  }

  static String optional(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.strip();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
