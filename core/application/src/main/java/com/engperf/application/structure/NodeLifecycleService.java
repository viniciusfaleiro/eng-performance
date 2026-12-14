package com.engperf.application.structure;

import com.engperf.application.audit.AuditTrail;
import com.engperf.application.port.inbound.AdminAuditUseCase.Actor;
import com.engperf.application.port.inbound.AdminAuditUseCase.Target;
import com.engperf.application.port.inbound.NodeLifecycleUseCase;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.audit.UndoSnapshot;
import com.engperf.domain.common.ConflictException;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Renames, archives and restores teams and verticals. Archiving is never a delete: the node keeps
 * every membership and repository link that explains its past, and only stops being offered from
 * the archive date on.
 */
public final class NodeLifecycleService implements NodeLifecycleUseCase {

  private static final String TEAM = "team";
  private static final String VERTICAL = "vertical";

  private final StructureRepositoryPort structure;
  private final AuditTrail audit;
  private final LifecycleRules rules;

  public NodeLifecycleService(StructureRepositoryPort structure, AuditTrail audit, Clock clock) {
    this.structure = Objects.requireNonNull(structure, "structure must not be null");
    this.audit = Objects.requireNonNull(audit, "audit must not be null");
    this.rules = new LifecycleRules(structure, Objects.requireNonNull(clock, "clock"));
  }

  @Override
  public AuditEntry renameTeam(Actor actor, String teamId, String name) {
    Team team = rules.team(teamId);
    Team renamed = structure.saveTeam(team.rename(name));
    return audit.recordUndoable(
        actor,
        "team.rename",
        new Target(TEAM, renamed.id(), renamed.name()),
        "Antes: " + team.name(),
        teamsOnly(List.of(team)));
  }

  @Override
  public AuditEntry renameVertical(Actor actor, String verticalId, String name) {
    Vertical vertical = vertical(verticalId);
    Vertical renamed = structure.saveVertical(vertical.rename(name));
    return audit.recordUndoable(
        actor,
        "vertical.rename",
        new Target(VERTICAL, renamed.id(), renamed.name()),
        "Antes: " + vertical.name(),
        verticalsOnly(vertical));
  }

  @Override
  public AuditEntry archiveTeam(Actor actor, String teamId, LocalDate lastDay, ArchivePlan plan) {
    Team team = rules.team(teamId);
    if (team.isArchived()) {
      throw new ConflictException("team is already archived");
    }
    LocalDate day = rules.pastOrToday(lastDay);
    ArchivePlan decided = plan == null ? new ArchivePlan(null, null) : plan;
    Team peopleTo = destinationOrNull(decided.movePeopleToTeamId(), teamId);
    Team reposTo = destinationOrNull(decided.moveRepositoriesToTeamId(), teamId);

    List<Person> members =
        structure.findPeople().stream()
            .filter(p -> p.currentTeamId().filter(teamId::equals).isPresent())
            .toList();
    List<Repository> repositories =
        structure.findRepositories().stream().filter(r -> teamId.equals(r.teamId())).toList();
    // Every membership is closed in memory first: one that cannot close refuses the whole archive.
    List<Person> moved = new ArrayList<>();
    for (Person member : members) {
      Person left = member.leaveTeam(day);
      moved.add(peopleTo == null ? left : left.moveToTeam(peopleTo.id(), day.plusDays(1)));
    }

    moved.forEach(structure::savePerson);
    if (reposTo != null) {
      repositories.forEach(r -> structure.saveRepository(r.assignTo(reposTo.id())));
    }
    structure.saveTeam(team.archive(day));

    return audit.recordUndoable(
        actor,
        "team.archive",
        new Target(TEAM, team.id(), team.name()),
        archiveDetail(day, members.size(), peopleTo, repositories.size(), reposTo),
        new UndoSnapshot(
            members,
            List.of(team),
            List.of(),
            reposTo == null ? List.of() : repositories,
            List.of()));
  }

  @Override
  public AuditEntry restoreTeam(Actor actor, String teamId) {
    Team team = rules.team(teamId);
    if (!team.isArchived()) {
      throw new ConflictException("team is not archived");
    }
    if (structure.findVertical(team.verticalId()).filter(Vertical::isArchived).isPresent()) {
      throw new ConflictException("restore the vertical first");
    }
    structure.saveTeam(team.restore());
    return audit.recordUndoable(
        actor,
        "team.restore",
        new Target(TEAM, team.id(), team.name()),
        "Estava arquivado desde " + LifecycleRules.br(team.archivedOn()),
        teamsOnly(List.of(team)));
  }

  @Override
  public AuditEntry archiveVertical(Actor actor, String verticalId, LocalDate lastDay) {
    Vertical vertical = vertical(verticalId);
    if (vertical.isArchived()) {
      throw new ConflictException("vertical is already archived");
    }
    LocalDate day = rules.pastOrToday(lastDay);
    long activeTeams =
        structure.findTeams().stream()
            .filter(t -> t.verticalId().equals(verticalId) && !t.isArchived())
            .count();
    if (activeTeams > 0) {
      throw new ConflictException("vertical still has active teams: " + activeTeams);
    }
    structure.saveVertical(vertical.archive(day));
    return audit.recordUndoable(
        actor,
        "vertical.archive",
        new Target(VERTICAL, vertical.id(), vertical.name()),
        "Arquivada a partir de " + LifecycleRules.br(day),
        verticalsOnly(vertical));
  }

  @Override
  public AuditEntry restoreVertical(Actor actor, String verticalId) {
    Vertical vertical = vertical(verticalId);
    if (!vertical.isArchived()) {
      throw new ConflictException("vertical is not archived");
    }
    structure.saveVertical(vertical.restore());
    return audit.recordUndoable(
        actor,
        "vertical.restore",
        new Target(VERTICAL, vertical.id(), vertical.name()),
        "Estava arquivada desde " + LifecycleRules.br(vertical.archivedOn()),
        verticalsOnly(vertical));
  }

  private Team destinationOrNull(String id, String archivingTeamId) {
    if (id == null || id.isBlank()) {
      return null;
    }
    if (id.equals(archivingTeamId)) {
      throw new ConflictException("destination must be another team");
    }
    return rules.destination(id);
  }

  private Vertical vertical(String id) {
    return structure
        .findVertical(id)
        .orElseThrow(() -> new NoSuchElementException("vertical not found: " + id));
  }

  private static String archiveDetail(
      LocalDate day, int people, Team peopleTo, int repositories, Team reposTo) {
    StringBuilder detail = new StringBuilder("Arquivado a partir de " + LifecycleRules.br(day));
    if (people > 0) {
      String who = people == 1 ? "1 pessoa" : people + " pessoas";
      detail
          .append(" · ")
          .append(who)
          .append(peopleTo == null ? " sem time" : " para " + peopleTo.name());
    }
    if (repositories > 0) {
      boolean one = repositories == 1;
      String kept = one ? " mantido no time" : " mantidos no time";
      detail
          .append(" · ")
          .append(one ? "1 repositório" : repositories + " repositórios")
          .append(reposTo == null ? kept : " para " + reposTo.name());
    }
    return detail.toString();
  }

  private static UndoSnapshot teamsOnly(List<Team> teams) {
    return new UndoSnapshot(List.of(), teams, List.of(), List.of(), List.of());
  }

  private static UndoSnapshot verticalsOnly(Vertical vertical) {
    return new UndoSnapshot(List.of(), List.of(), List.of(vertical), List.of(), List.of());
  }
}
