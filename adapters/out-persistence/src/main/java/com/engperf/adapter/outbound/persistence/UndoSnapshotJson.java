package com.engperf.adapter.outbound.persistence;

import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.audit.UndoSnapshot;
import com.engperf.domain.audit.UndoSnapshot.AccountState;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.TeamMembership;
import com.engperf.domain.structure.Vertical;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;

/**
 * JSON form of an {@link UndoSnapshot}. Kept as its own set of plain records, with dates as ISO
 * text, so what is stored does not change shape when a domain type gains a field.
 */
final class UndoSnapshotJson {

  private static final ObjectMapper JSON = new ObjectMapper();

  private UndoSnapshotJson() {}

  record Doc(
      List<PersonDoc> people,
      List<TeamDoc> teams,
      List<VerticalDoc> verticals,
      List<RepositoryDoc> repositories,
      List<AccountDoc> accounts) {}

  record PersonDoc(
      String id,
      String name,
      String email,
      List<MembershipDoc> memberships,
      String deactivatedOn) {}

  record MembershipDoc(String teamId, String start, String end) {}

  record TeamDoc(
      String id,
      String name,
      String verticalId,
      String managerId,
      String productionStageOverride,
      String archivedOn) {}

  record VerticalDoc(String id, String name, String managerId, String archivedOn) {}

  record RepositoryDoc(
      String key, String organization, String project, String teamId, String productionStage) {}

  record AccountDoc(String accountId, String status) {}

  static String write(UndoSnapshot snapshot) {
    if (snapshot == null) {
      return null;
    }
    Doc doc =
        new Doc(
            snapshot.people().stream().map(UndoSnapshotJson::person).toList(),
            snapshot.teams().stream()
                .map(
                    t ->
                        new TeamDoc(
                            t.id(),
                            t.name(),
                            t.verticalId(),
                            t.managerId(),
                            t.productionStageOverride(),
                            text(t.archivedOn())))
                .toList(),
            snapshot.verticals().stream()
                .map(v -> new VerticalDoc(v.id(), v.name(), v.managerId(), text(v.archivedOn())))
                .toList(),
            snapshot.repositories().stream()
                .map(
                    r ->
                        new RepositoryDoc(
                            r.key(),
                            r.organization(),
                            r.project(),
                            r.teamId(),
                            r.productionStage()))
                .toList(),
            snapshot.accounts().stream()
                .map(a -> new AccountDoc(a.accountId(), a.status().name()))
                .toList());
    try {
      return JSON.writeValueAsString(doc);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("could not serialize undo snapshot", e);
    }
  }

  static UndoSnapshot read(String json) {
    if (json == null || json.isBlank()) {
      return null;
    }
    Doc doc;
    try {
      doc = JSON.readValue(json, Doc.class);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("could not read undo snapshot", e);
    }
    return new UndoSnapshot(
        doc.people().stream()
            .map(
                p ->
                    new Person(
                        p.id(),
                        p.name(),
                        p.email(),
                        p.memberships().stream()
                            .map(
                                m -> new TeamMembership(m.teamId(), date(m.start()), date(m.end())))
                            .toList(),
                        date(p.deactivatedOn())))
            .toList(),
        doc.teams().stream()
            .map(
                t ->
                    new Team(
                        t.id(),
                        t.name(),
                        t.verticalId(),
                        t.managerId(),
                        t.productionStageOverride(),
                        date(t.archivedOn())))
            .toList(),
        doc.verticals().stream()
            .map(v -> new Vertical(v.id(), v.name(), v.managerId(), date(v.archivedOn())))
            .toList(),
        doc.repositories().stream()
            .map(
                r ->
                    new Repository(
                        r.key(), r.organization(), r.project(), r.teamId(), r.productionStage()))
            .toList(),
        doc.accounts().stream()
            .map(a -> new AccountState(a.accountId(), AccountStatus.valueOf(a.status())))
            .toList());
  }

  private static PersonDoc person(Person p) {
    return new PersonDoc(
        p.id(),
        p.name(),
        p.email().orElse(null),
        p.memberships().stream()
            .map(m -> new MembershipDoc(m.teamId(), text(m.start()), text(m.end())))
            .toList(),
        text(p.deactivatedOn().orElse(null)));
  }

  private static String text(LocalDate date) {
    return date == null ? null : date.toString();
  }

  private static LocalDate date(String text) {
    return text == null ? null : LocalDate.parse(text);
  }
}
