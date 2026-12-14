package com.engperf.application.port.inbound;

import com.engperf.application.port.inbound.AdminAuditUseCase.Actor;
import com.engperf.domain.audit.AuditEntry;
import java.time.LocalDate;
import java.util.Map;

/**
 * Inbound port: taking people off teams and out of the day-to-day without touching what was already
 * measured. Every operation is recorded and returns its record.
 */
public interface PersonLifecycleUseCase {

  /**
   * What to do with the management of the team a person is leaving.
   *
   * @param change {@code false} keeps the current manager
   * @param newManagerId the person taking over, or {@code null} to leave the team without a manager
   */
  record ManagerChange(boolean change, String newManagerId) {
    public static ManagerChange keep() {
      return new ManagerChange(false, null);
    }
  }

  /** Ends the person's membership on {@code lastDay}, leaving them without a team. */
  AuditEntry leaveTeam(Actor actor, String personId, LocalDate lastDay, ManagerChange manager);

  /** Moves the person to {@code teamId} from {@code effectiveDate}; also places a teamless one. */
  AuditEntry move(
      Actor actor, String personId, String teamId, LocalDate effectiveDate, ManagerChange manager);

  /**
   * Deactivates the person as of {@code lastDay}.
   *
   * @param disableAccount also disables the login account linked to the person
   * @param managerReplacements for each team or vertical the person manages, who takes over (a
   *     missing or blank value leaves it without a manager)
   */
  AuditEntry deactivate(
      Actor actor,
      String personId,
      LocalDate lastDay,
      boolean disableAccount,
      Map<String, String> managerReplacements);

  /** Reactivates the person, optionally placing them on a team from {@code effectiveDate}. */
  AuditEntry reactivate(Actor actor, String personId, String teamId, LocalDate effectiveDate);

  /** Deletes a person registered by mistake; refused when anything is attributed to them. */
  AuditEntry delete(Actor actor, String personId);
}
