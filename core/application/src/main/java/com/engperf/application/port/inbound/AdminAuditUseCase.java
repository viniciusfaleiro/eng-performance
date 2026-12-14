package com.engperf.application.port.inbound;

import com.engperf.domain.audit.AuditEntry;
import java.util.List;

/** Inbound port: the record of what was changed in the Admin, and the immediate undo. */
public interface AdminAuditUseCase {

  /** Who is making a change. */
  record Actor(String accountId, String name) {}

  /** What a recorded change is about. */
  record Target(String type, String id, String name) {}

  /** The most recent changes first. */
  List<AuditEntry> recent();

  /** Records a change that cannot be undone from the record. */
  AuditEntry record(Actor actor, String action, Target target, String detail);

  /**
   * Undoes a change that was just made, writing back what it touched. Only available for a short
   * while after the change; later it is refused, because the state may have moved on.
   */
  AuditEntry undo(Actor actor, String entryId);

  /** Whether the entry can still be undone now. */
  boolean undoable(AuditEntry entry);
}
