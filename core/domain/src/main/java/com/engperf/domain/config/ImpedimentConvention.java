package com.engperf.domain.config;

import com.engperf.domain.common.Text;

/**
 * Convention that marks a work item as impeded: the Picklist field whose value both signals the
 * impediment and names its reason.
 *
 * <p>It cannot be compiled in. The field is custom per organisation — it reaches the API by its
 * <em>reference name</em> ({@code Impediment}, {@code Custom.Impediment}, …), not by the label the
 * board displays.
 *
 * <p>An empty field is a valid configuration and means "this board has no impediment signal":
 * nothing is recognised as impeded and every flow figure is what it would be without this
 * convention, so a board that does not use the signal is never reinterpreted by a guess.
 */
public record ImpedimentConvention(String fieldName) {

  public ImpedimentConvention {
    fieldName = Text.optional(fieldName);
  }

  /**
   * The convention that recognises nothing — a new instance rather than a shared constant, because
   * a record compares by value and a cached one would only read as a singleton to static analysis.
   */
  public static ImpedimentConvention off() {
    return new ImpedimentConvention(null);
  }

  /** Whether the field is configured — false means the overlay is switched off entirely. */
  public boolean enabled() {
    return fieldName != null;
  }
}
