package com.engperf.adapter.inbound.web.admin;

import com.engperf.domain.audit.AuditEntry;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/** Request/response DTOs for the removal, archive and audit endpoints. */
final class LifecycleDtos {

  private LifecycleDtos() {}

  record LeaveTeamRequest(LocalDate lastDay, boolean changeManager, String newManagerId) {}

  record MoveRequest(
      String teamId, LocalDate effectiveDate, boolean changeManager, String newManagerId) {}

  record DeactivateRequest(
      LocalDate lastDay, Boolean disableAccount, Map<String, String> managerReplacements) {}

  record ReactivateRequest(String teamId, LocalDate effectiveDate) {}

  record RenameRequest(String name) {}

  record ArchiveTeamRequest(
      LocalDate lastDay, String movePeopleToTeamId, String moveRepositoriesToTeamId) {}

  record ArchiveVerticalRequest(LocalDate lastDay) {}

  /**
   * One recorded change as the Admin shows it.
   *
   * @param undoable whether it can still be undone now
   */
  record AuditView(
      String id,
      Instant occurredAt,
      String actorName,
      String action,
      String targetType,
      String targetId,
      String targetName,
      String detail,
      boolean undoable,
      boolean undone) {
    static AuditView from(AuditEntry e, boolean undoable) {
      return new AuditView(
          e.id(),
          e.occurredAt(),
          e.actorName(),
          e.action(),
          e.targetType(),
          e.targetId(),
          e.targetName(),
          e.detail(),
          undoable,
          e.undoneAt() != null);
    }
  }
}
