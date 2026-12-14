package com.engperf.application.structure;

import static com.engperf.application.structure.LifecycleFixture.ADMIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.engperf.application.port.inbound.AdminAuditUseCase.Target;
import com.engperf.application.port.inbound.PersonLifecycleUseCase.ManagerChange;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.common.ConflictException;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuditTrailTest {

  private LifecycleFixture fx;
  private PersonLifecycleService people;

  @BeforeEach
  void setUp() {
    fx = new LifecycleFixture();
    people = new PersonLifecycleService(fx.structure, fx.accounts, fx.audit, fx.clock);
  }

  @Test
  void recordsWhoDidWhatMostRecentFirst() {
    fx.audit.record(ADMIN, "team.create", new Target("team", "t:x", "X"), "");
    fx.clock.advanceMinutes(1);
    fx.audit.record(ADMIN, "account.delete", new Target("account", "u:x", "x@x.com"), "Perfil");

    assertThat(fx.audit.recent())
        .extracting(AuditEntry::action)
        .containsExactly("account.delete", "team.create");
    AuditEntry last = fx.audit.recent().get(0);
    assertThat(last.actorAccountId()).isEqualTo("u:admin");
    assertThat(last.targetType()).isEqualTo("account");
    assertThat(fx.audit.undoable(last)).isFalse();
  }

  @Test
  void aChangeIsUndoneOnceAndTheUndoIsItselfRecorded() {
    AuditEntry entry = people.leaveTeam(ADMIN, "p:bruno", null, ManagerChange.keep());

    AuditEntry undo = fx.audit.undo(ADMIN, entry.id());

    assertThat(fx.person("p:bruno").currentTeamId()).contains("t:checkout");
    assertThat(undo.action()).isEqualTo("undo");
    assertThat(undo.targetName()).isEqualTo("Bruno");
    assertThat(fx.audit.undoable(undo)).isFalse();
    assertThat(fx.auditLog.findById(entry.id()).orElseThrow().undoneAt()).isNotNull();
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> fx.audit.undo(ADMIN, entry.id()));
  }

  @Test
  void undoIsRefusedAfterTheWindowBecauseTheStateMayHaveMovedOn() {
    AuditEntry entry = people.leaveTeam(ADMIN, "p:bruno", null, null);
    fx.clock.advanceMinutes(11);

    assertThat(fx.audit.undoable(entry)).isFalse();
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> fx.audit.undo(ADMIN, entry.id()));
    assertThat(fx.person("p:bruno").currentTeamId()).isEmpty();
  }

  @Test
  void undoingAnUnknownOrIrreversibleEntryIsRefused() {
    AuditEntry plain = fx.audit.record(ADMIN, "team.create", new Target("team", "t:x", "X"), "");

    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> fx.audit.undo(ADMIN, "nope"));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> fx.audit.undo(ADMIN, plain.id()));
  }
}
