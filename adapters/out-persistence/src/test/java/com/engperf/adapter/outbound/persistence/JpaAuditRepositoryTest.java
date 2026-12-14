package com.engperf.adapter.outbound.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.audit.UndoSnapshot;
import com.engperf.domain.audit.UndoSnapshot.AccountState;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The admin audit record against a real PostgreSQL: Flyway builds the table, jsonb holds undo. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaAuditRepository.class)
@Testcontainers
class JpaAuditRepositoryTest {

  @Container @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  private static final Instant AT = Instant.parse("2026-12-14T12:00:00Z");

  @Autowired private JpaAuditRepository audit;

  private static AuditEntry entry(String id, Instant at, UndoSnapshot undo) {
    return new AuditEntry(
        id,
        at,
        "u:admin",
        "Admin Root",
        "person.deactivate",
        "person",
        "p:ana",
        "Ana",
        "Último dia",
        undo,
        null);
  }

  @Test
  void roundTripsAnEntryWithItsUndoSnapshot() {
    LocalDate jan1 = LocalDate.of(2026, 1, 1);
    Person ana =
        Person.create("p:ana", "Ana", "ana@x.com", "t:a", jan1)
            .moveToTeam("t:b", LocalDate.of(2026, 7, 1));
    Person off = Person.create("p:off", "Off", null, "t:a", jan1).deactivate(jan1.plusDays(9));
    UndoSnapshot snapshot =
        new UndoSnapshot(
            List.of(ana, off),
            List.of(new Team("t:a", "A", "v:p", "p:ana", "prod").archive(jan1.plusDays(30))),
            List.of(new Vertical("v:p", "P", "p:ana")),
            List.of(new Repository("repo-a", "org", "Proj", "t:a", "production")),
            List.of(new AccountState("u:ana", AccountStatus.INVITED)));

    audit.save(entry("e1", AT, snapshot));

    AuditEntry loaded = audit.findById("e1").orElseThrow();
    assertThat(loaded.actorName()).isEqualTo("Admin Root");
    assertThat(loaded.action()).isEqualTo("person.deactivate");
    assertThat(loaded.detail()).isEqualTo("Último dia");
    assertThat(loaded.occurredAt()).isEqualTo(AT);
    assertThat(loaded.undoneAt()).isNull();
    UndoSnapshot undo = loaded.undo();
    assertThat(undo.people()).hasSize(2);
    assertThat(undo.people().get(0).memberships()).isEqualTo(ana.memberships());
    assertThat(undo.people().get(0).email()).contains("ana@x.com");
    assertThat(undo.people().get(1).deactivatedOn()).contains(jan1.plusDays(9));
    assertThat(undo.teams()).isEqualTo(snapshot.teams());
    assertThat(undo.verticals()).isEqualTo(snapshot.verticals());
    assertThat(undo.repositories()).isEqualTo(snapshot.repositories());
    assertThat(undo.accounts()).isEqualTo(snapshot.accounts());
  }

  @Test
  void anEntryWithoutUndoStaysWithoutAndCanBeMarkedUndone() {
    audit.save(entry("e2", AT, null));
    assertThat(audit.findById("e2").orElseThrow().undo()).isNull();

    audit.save(audit.findById("e2").orElseThrow().undone(AT.plusSeconds(30)));
    assertThat(audit.findById("e2").orElseThrow().undoneAt()).isEqualTo(AT.plusSeconds(30));
    assertThat(audit.findById("nope")).isEmpty();
  }

  @Test
  void listsTheMostRecentFirstUpToTheLimit() {
    audit.save(entry("old", AT.minusSeconds(120), null));
    audit.save(entry("mid", AT.minusSeconds(60), null));
    audit.save(entry("new", AT, null));

    assertThat(audit.findRecent(2)).extracting(AuditEntry::id).containsExactly("new", "mid");
  }
}
