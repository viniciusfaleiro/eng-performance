package com.engperf.domain.structure;

import java.time.LocalDate;

/**
 * Middle level of the hierarchy. Belongs to exactly one {@link Vertical}.
 *
 * @param managerId manually assigned manager (a Person id), or {@code null}
 * @param productionStageOverride overrides the global production-stage rule, or {@code null}
 * @param archivedOn last day the team existed, or {@code null} while active. An archived team keeps
 *     its history: periods up to that day still read it.
 */
public record Team(
    String id,
    String name,
    String verticalId,
    String managerId,
    String productionStageOverride,
    LocalDate archivedOn) {
  public Team {
    id = Validation.text(id, "team id");
    name = Validation.text(name, "team name");
    verticalId = Validation.text(verticalId, "vertical id");
    managerId = Validation.optional(managerId);
    productionStageOverride = Validation.singleSpaced(productionStageOverride);
  }

  /** An active team. */
  public Team(
      String id, String name, String verticalId, String managerId, String productionStageOverride) {
    this(id, name, verticalId, managerId, productionStageOverride, null);
  }

  public Team withManager(String newManagerId) {
    return new Team(id, name, verticalId, newManagerId, productionStageOverride, archivedOn);
  }

  public Team rename(String newName) {
    return new Team(id, newName, verticalId, managerId, productionStageOverride, archivedOn);
  }

  public Team archive(LocalDate lastDay) {
    java.util.Objects.requireNonNull(lastDay, "archive date must not be null");
    return new Team(id, name, verticalId, managerId, productionStageOverride, lastDay);
  }

  public Team restore() {
    return new Team(id, name, verticalId, managerId, productionStageOverride, null);
  }

  public boolean isArchived() {
    return archivedOn != null;
  }

  /** Whether the team still existed at some point of a period starting on {@code periodStart}. */
  public boolean existedFrom(LocalDate periodStart) {
    return archivedOn == null || !periodStart.isAfter(archivedOn);
  }
}
