package com.engperf.application.port.inbound;

import com.engperf.application.port.inbound.AdminAuditUseCase.Actor;
import com.engperf.domain.audit.AuditEntry;
import java.time.LocalDate;

/**
 * Inbound port: renaming, archiving and restoring teams and verticals. Archiving never deletes: the
 * node leaves navigation from that day on and stays in the periods in which it existed.
 */
public interface NodeLifecycleUseCase {

  /**
   * What happens to the members and repositories of a team being archived.
   *
   * @param movePeopleToTeamId team that takes the members from the next day, or {@code null} to
   *     leave them without a team
   * @param moveRepositoriesToTeamId team that takes the repositories, or {@code null} to keep them
   *     on the archived team (their history stays where it is)
   */
  record ArchivePlan(String movePeopleToTeamId, String moveRepositoriesToTeamId) {}

  AuditEntry renameTeam(Actor actor, String teamId, String name);

  AuditEntry renameVertical(Actor actor, String verticalId, String name);

  AuditEntry archiveTeam(Actor actor, String teamId, LocalDate lastDay, ArchivePlan plan);

  AuditEntry restoreTeam(Actor actor, String teamId);

  /** Refused while the vertical still has active teams. */
  AuditEntry archiveVertical(Actor actor, String verticalId, LocalDate lastDay);

  AuditEntry restoreVertical(Actor actor, String verticalId);
}
