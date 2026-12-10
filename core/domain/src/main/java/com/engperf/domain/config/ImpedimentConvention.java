package com.engperf.domain.config;

import java.util.Arrays;
import java.util.List;

/**
 * Convention that marks a work item as impeded: the Picklist fields whose value both signals the
 * impediment and names its reason, in priority order.
 *
 * <p>It cannot be compiled in. The fields are custom per organisation — they reach the API by their
 * <em>reference name</em> ({@code Custom.impediment}, {@code Custom.Impedimento}, …), not by the
 * label the board displays — and one organisation may use more than one, typically one per process
 * that had the field created on its own. So the convention is a comma-separated list: an item is
 * impeded while any of them is set, and the first one set names the reason.
 *
 * <p>{@code fieldName} keeps the list as text, normalised to {@code a, b} (surrounding spaces and
 * empty entries dropped), because that is how it is stored and exchanged; {@link #fieldNames()} is
 * the parsed list. An empty list is a valid configuration and means "this board has no impediment
 * signal": nothing is recognised as impeded and every flow figure is what it would be without this
 * convention, so a board that does not use the signal is never reinterpreted by a guess.
 */
public record ImpedimentConvention(String fieldName) {

  /** The fields the organisation uses today, seeded on first boot. */
  public static final String DEFAULT_FIELDS = "Custom.impediment, Custom.Impedimento";

  public ImpedimentConvention {
    String joined = String.join(", ", parse(fieldName));
    fieldName = joined.isEmpty() ? null : joined;
  }

  /**
   * The convention that recognises nothing — a new instance rather than a shared constant, because
   * a record compares by value and a cached one would only read as a singleton to static analysis.
   */
  public static ImpedimentConvention off() {
    return new ImpedimentConvention(null);
  }

  /** The configured reference names, in priority order. */
  public List<String> fieldNames() {
    return parse(fieldName);
  }

  /** Whether any field is configured — false means the overlay is switched off entirely. */
  public boolean enabled() {
    return fieldName != null;
  }

  private static List<String> parse(String text) {
    if (text == null) {
      return List.of();
    }
    return Arrays.stream(text.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
  }
}
