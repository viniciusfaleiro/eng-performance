package com.engperf.domain.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditEntryTest {

  private static final Instant AT = Instant.parse("2026-12-14T12:00:00Z");
  private static final Duration WINDOW = Duration.ofMinutes(10);

  private static AuditEntry entry(UndoSnapshot undo) {
    return new AuditEntry(
        "a1",
        AT,
        "u:admin",
        "Admin",
        "person.leave-team",
        "person",
        "p:ana",
        "Ana",
        null,
        undo,
        null);
  }

  private static UndoSnapshot snapshot() {
    return new UndoSnapshot(List.of(), List.of(), List.of(), List.of(), List.of());
  }

  @Test
  void aChangeIsUndoableOnlyInsideTheWindowAndOnlyOnce() {
    AuditEntry entry = entry(snapshot());

    assertThat(entry.detail()).isEmpty();
    assertThat(entry.undoableAt(AT.plusSeconds(60), WINDOW)).isTrue();
    assertThat(entry.undoableAt(AT.plus(WINDOW), WINDOW)).isTrue();
    assertThat(entry.undoableAt(AT.plus(WINDOW).plusSeconds(1), WINDOW)).isFalse();
    assertThat(entry.undone(AT.plusSeconds(5)).undoableAt(AT.plusSeconds(60), WINDOW)).isFalse();
    assertThat(entry.undone(AT.plusSeconds(5)).undoneAt()).isEqualTo(AT.plusSeconds(5));
  }

  @Test
  void aChangeWithoutASnapshotIsNeverUndoable() {
    assertThat(entry(null).undoableAt(AT, WINDOW)).isFalse();
  }
}
