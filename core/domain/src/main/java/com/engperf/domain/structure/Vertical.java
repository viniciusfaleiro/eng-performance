package com.engperf.domain.structure;

import java.time.LocalDate;

/**
 * Top level of the fixed three-level hierarchy (Vertical → Team → Person).
 *
 * @param managerId the manually assigned manager (a Person id), or {@code null}
 * @param archivedOn last day the vertical existed, or {@code null} while active
 */
public record Vertical(String id, String name, String managerId, LocalDate archivedOn) {
  public Vertical {
    id = Validation.text(id, "vertical id");
    name = Validation.text(name, "vertical name");
    managerId = Validation.optional(managerId);
  }

  /** An active vertical. */
  public Vertical(String id, String name, String managerId) {
    this(id, name, managerId, null);
  }

  public Vertical withManager(String newManagerId) {
    return new Vertical(id, name, newManagerId, archivedOn);
  }

  public Vertical rename(String newName) {
    return new Vertical(id, newName, managerId, archivedOn);
  }

  public Vertical archive(LocalDate lastDay) {
    java.util.Objects.requireNonNull(lastDay, "archive date must not be null");
    return new Vertical(id, name, managerId, lastDay);
  }

  public Vertical restore() {
    return new Vertical(id, name, managerId, null);
  }

  public boolean isArchived() {
    return archivedOn != null;
  }

  /** Whether the vertical still existed at some point of a period starting on that day. */
  public boolean existedFrom(LocalDate periodStart) {
    return archivedOn == null || !periodStart.isAfter(archivedOn);
  }
}
