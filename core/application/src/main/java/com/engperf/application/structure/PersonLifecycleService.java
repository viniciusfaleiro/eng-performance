package com.engperf.application.structure;

import com.engperf.application.audit.AuditTrail;
import com.engperf.application.port.inbound.AdminAuditUseCase.Actor;
import com.engperf.application.port.inbound.AdminAuditUseCase.Target;
import com.engperf.application.port.inbound.PersonLifecycleUseCase;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.application.port.outbound.UserAccountRepositoryPort;
import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.account.UserAccount;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.audit.UndoSnapshot;
import com.engperf.domain.audit.UndoSnapshot.AccountState;
import com.engperf.domain.common.ConflictException;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.TeamMembership;
import com.engperf.domain.structure.Vertical;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Takes people off teams and out of the day-to-day. Nothing here touches an event or a closed
 * membership: the past stays attributed exactly as it was, and what changes is only who a person's
 * work counts for from a date on.
 */
public final class PersonLifecycleService implements PersonLifecycleUseCase {

  private static final String PERSON = "person";

  private final StructureRepositoryPort structure;
  private final UserAccountRepositoryPort accounts;
  private final AuditTrail audit;
  private final LifecycleRules rules;

  public PersonLifecycleService(
      StructureRepositoryPort structure,
      UserAccountRepositoryPort accounts,
      AuditTrail audit,
      Clock clock) {
    this.structure = Objects.requireNonNull(structure, "structure must not be null");
    this.accounts = Objects.requireNonNull(accounts, "accounts must not be null");
    this.audit = Objects.requireNonNull(audit, "audit must not be null");
    this.rules = new LifecycleRules(structure, Objects.requireNonNull(clock, "clock"));
  }

  @Override
  public AuditEntry leaveTeam(
      Actor actor, String personId, LocalDate lastDay, ManagerChange manager) {
    Person person = rules.person(personId);
    LocalDate day = rules.pastOrToday(lastDay);
    TeamMembership open =
        person.openMembership().orElseThrow(() -> new ConflictException("person is not on a team"));
    Optional<Team> team = structure.findTeam(open.teamId());
    String teamName = team.map(Team::name).orElse(open.teamId());
    List<Team> touched = new ArrayList<>();
    Person left = person.leaveTeam(day);
    Optional<Team> handedOver = handOver(team, person, manager, touched);

    structure.savePerson(left);
    handedOver.ifPresent(structure::saveTeam);
    String managerNote = managerNote(handedOver);

    return audit.recordUndoable(
        actor,
        "person.leave-team",
        target(person),
        "Saiu de " + teamName + " · último dia " + LifecycleRules.br(day) + managerNote,
        new UndoSnapshot(List.of(person), touched, List.of(), List.of(), List.of()));
  }

  @Override
  public AuditEntry move(
      Actor actor, String personId, String teamId, LocalDate effectiveDate, ManagerChange manager) {
    Person person = rules.person(personId);
    Team destination = rules.destination(teamId);
    LocalDate day = rules.pastOrToday(effectiveDate);
    Optional<Team> origin = person.currentTeamId().flatMap(structure::findTeam);
    if (origin.map(Team::id).filter(destination.id()::equals).isPresent()) {
      throw new ConflictException("person is already on this team");
    }
    List<Team> touched = new ArrayList<>();
    Person moved = person.moveToTeam(destination.id(), day);
    Optional<Team> handedOver = handOver(origin, person, manager, touched);

    structure.savePerson(moved);
    handedOver.ifPresent(structure::saveTeam);
    String managerNote = managerNote(handedOver);

    String detail =
        origin
                .map(t -> t.name() + " → " + destination.name())
                .orElse("Entrou em " + destination.name())
            + " · a partir de "
            + LifecycleRules.br(day)
            + managerNote;
    return audit.recordUndoable(
        actor,
        origin.isPresent() ? "person.move" : "person.join-team",
        target(person),
        detail,
        new UndoSnapshot(List.of(person), touched, List.of(), List.of(), List.of()));
  }

  @Override
  public AuditEntry deactivate(
      Actor actor,
      String personId,
      LocalDate lastDay,
      boolean disableAccount,
      Map<String, String> managerReplacements) {
    Person person = rules.person(personId);
    LocalDate day = rules.pastOrToday(lastDay);
    Map<String, String> replacements = managerReplacements == null ? Map.of() : managerReplacements;
    Person deactivated = person.deactivate(day);

    List<Team> teams =
        structure.findTeams().stream().filter(t -> personId.equals(t.managerId())).toList();
    List<Vertical> verticals =
        structure.findVerticals().stream().filter(v -> personId.equals(v.managerId())).toList();
    List<UserAccount> toDisable = disableAccount ? activeAccountsOf(personId) : List.of();
    List<AccountState> accountStates =
        toDisable.stream().map(a -> new AccountState(a.id(), a.status())).toList();
    // Every replacement is validated before anything is written.
    List<Team> newTeams = new ArrayList<>();
    for (Team team : teams) {
      newTeams.add(team.withManager(rules.replacement(replacements.get(team.id()), personId)));
    }
    List<Vertical> newVerticals = new ArrayList<>();
    for (Vertical vertical : verticals) {
      newVerticals.add(
          vertical.withManager(rules.replacement(replacements.get(vertical.id()), personId)));
    }

    structure.savePerson(deactivated);
    newTeams.forEach(structure::saveTeam);
    newVerticals.forEach(structure::saveVertical);
    for (UserAccount account : toDisable) {
      accounts.save(
          account.withProfile(
              account.name(), account.role(), AccountStatus.DISABLED, account.personId()));
    }

    String detail =
        "Último dia: "
            + LifecycleRules.br(day)
            + (toDisable.isEmpty() ? "" : " · conta desativada junto")
            + (teams.isEmpty() && verticals.isEmpty() ? "" : " · deixou a gestão");
    return audit.recordUndoable(
        actor,
        "person.deactivate",
        target(person),
        detail,
        new UndoSnapshot(List.of(person), teams, verticals, List.of(), accountStates));
  }

  @Override
  public AuditEntry reactivate(
      Actor actor, String personId, String teamId, LocalDate effectiveDate) {
    Person person = rules.person(personId);
    Person active = person.reactivate();
    String detail = "Sem time";
    if (teamId != null && !teamId.isBlank()) {
      Team destination = rules.destination(teamId);
      LocalDate day = rules.pastOrToday(effectiveDate);
      active = active.moveToTeam(destination.id(), day);
      detail = "Entrou em " + destination.name() + " em " + LifecycleRules.br(day);
    }
    structure.savePerson(active);
    return audit.recordUndoable(
        actor,
        "person.reactivate",
        target(person),
        detail,
        new UndoSnapshot(List.of(person), List.of(), List.of(), List.of(), List.of()));
  }

  @Override
  public AuditEntry delete(Actor actor, String personId) {
    Person person = rules.person(personId);
    boolean hasIdentities =
        structure.findIdentities().stream().anyMatch(i -> personId.equals(i.personId()));
    if (hasIdentities) {
      // Events reach a person only through an identity: no identity, nothing attributed.
      throw new ConflictException(
          "person has attributed history and cannot be deleted; deactivate instead");
    }
    for (Team team : structure.findTeams()) {
      if (personId.equals(team.managerId())) {
        structure.saveTeam(team.withManager(null));
      }
    }
    for (Vertical vertical : structure.findVerticals()) {
      if (personId.equals(vertical.managerId())) {
        structure.saveVertical(vertical.withManager(null));
      }
    }
    for (UserAccount account : accounts.findAll()) {
      if (personId.equals(account.personId())) {
        accounts.save(account.withProfile(account.name(), account.role(), account.status(), null));
      }
    }
    structure.deletePerson(personId);
    return audit.record(actor, "person.delete", target(person), "Cadastro sem histórico atribuído");
  }

  /**
   * Resolves the manager decision for the team being left, without writing: the team as it should
   * be saved, or empty when its management does not change. Validated before anything is written,
   * so a refused replacement leaves the person where they were.
   */
  private Optional<Team> handOver(
      Optional<Team> team, Person leaving, ManagerChange manager, List<Team> touched) {
    if (manager == null || !manager.change() || team.isEmpty()) {
      return Optional.empty();
    }
    Team current = team.get();
    if (!leaving.id().equals(current.managerId())) {
      return Optional.empty();
    }
    String next = rules.replacement(manager.newManagerId(), leaving.id());
    touched.add(current);
    return Optional.of(current.withManager(next));
  }

  private String managerNote(Optional<Team> handedOver) {
    return handedOver.map(t -> " · gestor: " + rules.personName(t.managerId())).orElse("");
  }

  private static Target target(Person person) {
    return new Target(PERSON, person.id(), person.name());
  }

  private List<UserAccount> activeAccountsOf(String personId) {
    return accounts.findAll().stream()
        .filter(a -> personId.equals(a.personId()) && a.status() != AccountStatus.DISABLED)
        .toList();
  }
}
