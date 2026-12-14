package com.engperf.application.audit;

import com.engperf.application.port.inbound.AdminAuditUseCase;
import com.engperf.application.port.outbound.AuditPort;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.application.port.outbound.UserAccountRepositoryPort;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.audit.UndoSnapshot;
import com.engperf.domain.common.ConflictException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

/**
 * Keeps the record of administrative changes and undoes the ones that were just made.
 *
 * <p>Undo is deliberately short-lived. It writes back the state the change found, which is only
 * right while nothing else has moved; after the window it is refused rather than risk overwriting a
 * later change.
 */
public final class AuditTrail implements AdminAuditUseCase {

  /** How long a change stays undoable. */
  public static final Duration UNDO_WINDOW = Duration.ofMinutes(10);

  private static final int RECENT_LIMIT = 200;

  private final AuditPort audit;
  private final StructureRepositoryPort structure;
  private final UserAccountRepositoryPort accounts;
  private final Clock clock;

  public AuditTrail(
      AuditPort audit,
      StructureRepositoryPort structure,
      UserAccountRepositoryPort accounts,
      Clock clock) {
    this.audit = Objects.requireNonNull(audit, "audit must not be null");
    this.structure = Objects.requireNonNull(structure, "structure must not be null");
    this.accounts = Objects.requireNonNull(accounts, "accounts must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  @Override
  public List<AuditEntry> recent() {
    return audit.findRecent(RECENT_LIMIT);
  }

  @Override
  public AuditEntry record(Actor actor, String action, Target target, String detail) {
    return recordUndoable(actor, action, target, detail, null);
  }

  /** Records a change together with what to write back if it is undone right away. */
  public AuditEntry recordUndoable(
      Actor actor, String action, Target target, String detail, UndoSnapshot undo) {
    Objects.requireNonNull(actor, "actor must not be null");
    Objects.requireNonNull(target, "target must not be null");
    return audit.save(
        new AuditEntry(
            UUID.randomUUID().toString(),
            clock.instant(),
            actor.accountId(),
            actor.name(),
            action,
            target.type(),
            target.id(),
            target.name(),
            detail,
            undo,
            null));
  }

  @Override
  public AuditEntry undo(Actor actor, String entryId) {
    AuditEntry entry =
        audit
            .findById(entryId)
            .orElseThrow(() -> new NoSuchElementException("audit entry not found: " + entryId));
    if (!undoable(entry)) {
      throw new ConflictException("this change can no longer be undone");
    }
    restore(entry.undo());
    audit.save(entry.undone(clock.instant()));
    return record(
        actor,
        "undo",
        new Target(entry.targetType(), entry.targetId(), entry.targetName()),
        "Desfez: " + entry.detail());
  }

  @Override
  public boolean undoable(AuditEntry entry) {
    return entry.undoableAt(clock.instant(), UNDO_WINDOW);
  }

  private void restore(UndoSnapshot snapshot) {
    snapshot.verticals().forEach(structure::saveVertical);
    snapshot.teams().forEach(structure::saveTeam);
    snapshot.people().forEach(structure::savePerson);
    snapshot.repositories().forEach(structure::saveRepository);
    for (UndoSnapshot.AccountState state : snapshot.accounts()) {
      accounts
          .findById(state.accountId())
          .ifPresent(
              a -> accounts.save(a.withProfile(a.name(), a.role(), state.status(), a.personId())));
    }
  }
}
