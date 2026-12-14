package com.engperf.application.structure;

import com.engperf.application.metrics.StructureIndex;
import com.engperf.application.metrics.StructureIndex.Attribution;
import com.engperf.application.port.inbound.AdminImpactUseCase;
import com.engperf.application.port.outbound.EventStorePort;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.application.port.outbound.UserAccountRepositoryPort;
import com.engperf.domain.metrics.AttributionScope;
import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.structure.CommitterIdentity;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.TeamMembership;
import com.engperf.domain.structure.Vertical;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Counts, on the ingested events, what a removal would change. It attributes exactly as the engine
 * does (committer identity → person → team on the event's date, else repository → team), so the
 * numbers shown before confirming are the ones the dashboards will show after.
 */
public final class AdminImpactService implements AdminImpactUseCase {

  private final StructureRepositoryPort structure;
  private final EventStorePort events;
  private final UserAccountRepositoryPort accounts;
  private final Clock clock;

  public AdminImpactService(
      StructureRepositoryPort structure,
      EventStorePort events,
      UserAccountRepositoryPort accounts,
      Clock clock) {
    this.structure = Objects.requireNonNull(structure, "structure must not be null");
    this.events = Objects.requireNonNull(events, "events must not be null");
    this.accounts = Objects.requireNonNull(accounts, "accounts must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  @Override
  public PersonImpact person(String personId, LocalDate date) {
    Person person =
        structure
            .findPerson(personId)
            .orElseThrow(() -> new NoSuchElementException("person not found: " + personId));
    LocalDate day = date == null ? LocalDate.now(clock) : date;
    List<Team> teams = structure.findTeams();
    Set<String> identities = new HashSet<>();
    for (CommitterIdentity identity : structure.findIdentities()) {
      if (personId.equals(identity.personId())) {
        identities.add(identity.identity());
      }
    }
    StructureIndex index = index(teams);
    List<LocalDate> attributedDays = new ArrayList<>();
    for (RawEvent event : loadAll()) {
      if (event.committerIdentity() != null
          && identities.contains(event.committerIdentity())
          && index.attribute(event, AttributionScope.PERSON).isPresent()) {
        attributedDays.add(event.occurredOn());
      }
    }

    List<Stay> stays = new ArrayList<>();
    long kept = 0;
    long after = 0;
    for (TeamMembership m : person.memberships()) {
      long count = attributedDays.stream().filter(d -> within(m, d)).count();
      stays.add(new Stay(m.teamId(), teamName(teams, m.teamId()), m.start(), m.end(), count));
      if (m.isOpen()) {
        after = attributedDays.stream().filter(d -> within(m, d) && d.isAfter(day)).count();
        kept = count - after;
      }
    }
    Optional<TeamMembership> open = person.openMembership();
    return new PersonImpact(
        person.id(),
        person.name(),
        day,
        open.map(TeamMembership::teamId).orElse(null),
        open.map(m -> teamName(teams, m.teamId())).orElse(null),
        open.map(TeamMembership::start).orElse(null),
        attributedDays.size(),
        kept,
        after,
        stays,
        identities.stream().sorted().toList(),
        managed(personId, teams),
        accounts.findAll().stream()
            .filter(a -> personId.equals(a.personId()))
            .findFirst()
            .map(
                a ->
                    new LinkedAccount(
                        a.id(),
                        a.email(),
                        a.role().name().toLowerCase(Locale.ROOT),
                        a.status().name().toLowerCase(Locale.ROOT)))
            .orElse(null),
        identities.isEmpty());
  }

  @Override
  public TeamImpact team(String teamId, LocalDate date) {
    List<Team> teams = structure.findTeams();
    Team team =
        teams.stream()
            .filter(t -> t.id().equals(teamId))
            .findFirst()
            .orElseThrow(() -> new NoSuchElementException("team not found: " + teamId));
    LocalDate day = date == null ? LocalDate.now(clock) : date;
    List<RawEvent> all = loadAll();
    StructureIndex index = index(teams);
    long kept = 0;
    long after = 0;
    for (RawEvent event : all) {
      Optional<Attribution> a = attribute(index, event);
      if (a.isPresent() && teamId.equals(a.get().teamId())) {
        if (event.occurredOn().isAfter(day)) {
          after++;
        } else {
          kept++;
        }
      }
    }
    List<Member> members =
        structure.findPeople().stream()
            .filter(p -> p.currentTeamId().filter(teamId::equals).isPresent())
            .map(p -> new Member(p.id(), p.name()))
            .toList();
    List<RepositoryLoad> repositories =
        structure.findRepositories().stream()
            .filter(r -> teamId.equals(r.teamId()))
            .map(r -> new RepositoryLoad(r.key(), countOfRepository(all, r.key())))
            .toList();
    return new TeamImpact(
        team.id(),
        team.name(),
        structure.findVertical(team.verticalId()).map(Vertical::name).orElse(team.verticalId()),
        day,
        managerName(team.managerId()),
        kept,
        after,
        members,
        repositories);
  }

  @Override
  public VerticalImpact vertical(String verticalId) {
    Vertical vertical =
        structure
            .findVertical(verticalId)
            .orElseThrow(() -> new NoSuchElementException("vertical not found: " + verticalId));
    List<Member> activeTeams =
        structure.findTeams().stream()
            .filter(t -> t.verticalId().equals(verticalId) && !t.isArchived())
            .map(t -> new Member(t.id(), t.name()))
            .toList();
    return new VerticalImpact(
        vertical.id(), vertical.name(), managerName(vertical.managerId()), activeTeams);
  }

  @Override
  public RepositoryImpact repository(String key) {
    Repository repository =
        structure
            .findRepository(key)
            .orElseThrow(() -> new NoSuchElementException("repository not found: " + key));
    List<RawEvent> all = loadAll();
    long deploys =
        all.stream()
            .filter(e -> e.type() == EventType.DEPLOY && sameRepository(e, repository.key()))
            .count();
    return new RepositoryImpact(
        repository.key(),
        repository.teamId(),
        repository.teamId() == null ? null : teamName(structure.findTeams(), repository.teamId()),
        countOfRepository(all, repository.key()),
        deploys);
  }

  private StructureIndex index(List<Team> teams) {
    return new StructureIndex(
        structure.findPeople(), teams, structure.findRepositories(), structure.findIdentities());
  }

  private List<RawEvent> loadAll() {
    List<RawEvent> all = new ArrayList<>();
    for (EventType type : EventType.values()) {
      all.addAll(events.findByType(type));
    }
    return all;
  }

  /** Committer identity → person first; failing that, repository → team. */
  private static Optional<Attribution> attribute(StructureIndex index, RawEvent event) {
    Optional<Attribution> a = Optional.empty();
    if (event.committerIdentity() != null) {
      a = index.attribute(event, AttributionScope.PERSON);
    }
    if (a.isEmpty() && event.repoKey() != null) {
      a = index.attribute(event, AttributionScope.REPO);
    }
    return a;
  }

  private List<Managed> managed(String personId, List<Team> teams) {
    List<Managed> managed = new ArrayList<>();
    for (Team team : teams) {
      if (!team.isArchived() && personId.equals(team.managerId())) {
        managed.add(new Managed(team.id(), team.name(), "team"));
      }
    }
    for (Vertical vertical : structure.findVerticals()) {
      if (!vertical.isArchived() && personId.equals(vertical.managerId())) {
        managed.add(new Managed(vertical.id(), vertical.name(), "vertical"));
      }
    }
    return managed;
  }

  private String managerName(String managerId) {
    return managerId == null
        ? null
        : structure.findPerson(managerId).map(Person::name).orElse(managerId);
  }

  private static long countOfRepository(List<RawEvent> all, String key) {
    return all.stream().filter(e -> sameRepository(e, key)).count();
  }

  private static boolean sameRepository(RawEvent event, String key) {
    return event.repoKey() != null && event.repoKey().equalsIgnoreCase(key);
  }

  private static boolean within(TeamMembership m, LocalDate day) {
    return !day.isBefore(m.start()) && (m.end() == null || !day.isAfter(m.end()));
  }

  private static String teamName(List<Team> teams, String teamId) {
    return teams.stream()
        .filter(t -> t.id().equals(teamId))
        .map(Team::name)
        .findFirst()
        .orElse(teamId);
  }
}
