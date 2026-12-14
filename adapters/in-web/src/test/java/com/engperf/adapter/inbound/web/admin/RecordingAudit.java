package com.engperf.adapter.inbound.web.admin;

import com.engperf.application.port.inbound.AdminAuditUseCase;
import com.engperf.domain.audit.AuditEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** In-memory audit for the web tests: keeps what was recorded so a test can assert on it. */
public final class RecordingAudit implements AdminAuditUseCase {

  private final List<AuditEntry> entries = new ArrayList<>();

  @Override
  public List<AuditEntry> recent() {
    return List.copyOf(entries);
  }

  @Override
  public AuditEntry record(Actor actor, String action, Target target, String detail) {
    AuditEntry entry =
        new AuditEntry(
            "a" + entries.size(),
            Instant.parse("2026-12-14T12:00:00Z"),
            actor.accountId(),
            actor.name(),
            action,
            target.type(),
            target.id(),
            target.name(),
            detail,
            null,
            null);
    entries.add(entry);
    return entry;
  }

  @Override
  public AuditEntry undo(Actor actor, String entryId) {
    throw new UnsupportedOperationException("not used by these tests");
  }

  @Override
  public boolean undoable(AuditEntry entry) {
    return false;
  }

  /** The action codes recorded so far, in order. */
  public List<String> actions() {
    return entries.stream().map(AuditEntry::action).toList();
  }
}
