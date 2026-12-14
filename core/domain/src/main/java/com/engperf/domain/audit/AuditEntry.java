package com.engperf.domain.audit;

import java.time.Instant;
import java.util.Objects;

/**
 * One administrative change, as it is kept for the record: who did what to which entity, and when.
 *
 * @param action stable code of the change, e.g. {@code person.leave-team}
 * @param targetType one of {@code person}, {@code team}, {@code vertical}, {@code account}, {@code
 *     repository}
 * @param detail human-readable description of what changed
 * @param undo what to restore if the change is undone right away, or {@code null} when the change
 *     cannot be undone from the record
 * @param undoneAt when the change was undone, or {@code null}
 */
public record AuditEntry(
    String id,
    Instant occurredAt,
    String actorAccountId,
    String actorName,
    String action,
    String targetType,
    String targetId,
    String targetName,
    String detail,
    UndoSnapshot undo,
    Instant undoneAt) {
  public AuditEntry {
    Objects.requireNonNull(id, "id must not be null");
    Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    Objects.requireNonNull(action, "action must not be null");
    Objects.requireNonNull(targetType, "targetType must not be null");
    actorName = actorName == null ? "" : actorName;
    targetName = targetName == null ? "" : targetName;
    detail = detail == null ? "" : detail;
  }

  /** Whether the change can still be undone at {@code now}, given how long undo stays open. */
  public boolean undoableAt(Instant now, java.time.Duration window) {
    return undo != null && undoneAt == null && !now.isAfter(occurredAt.plus(window));
  }

  public AuditEntry undone(Instant at) {
    return new AuditEntry(
        id,
        occurredAt,
        actorAccountId,
        actorName,
        action,
        targetType,
        targetId,
        targetName,
        detail,
        undo,
        at);
  }
}
