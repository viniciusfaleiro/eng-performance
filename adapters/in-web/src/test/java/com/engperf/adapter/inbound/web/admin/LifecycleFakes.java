package com.engperf.adapter.inbound.web.admin;

import com.engperf.application.port.outbound.AuditPort;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.application.port.outbound.UserAccountRepositoryPort;
import com.engperf.domain.account.UserAccount;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.structure.CommitterIdentity;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory ports for the lifecycle API tests. */
final class LifecycleFakes {

  private LifecycleFakes() {}

  static final class Audit implements AuditPort {
    private final List<AuditEntry> entries = new ArrayList<>();

    @Override
    public AuditEntry save(AuditEntry entry) {
      entries.removeIf(e -> e.id().equals(entry.id()));
      entries.add(entry);
      return entry;
    }

    @Override
    public Optional<AuditEntry> findById(String id) {
      return entries.stream().filter(e -> e.id().equals(id)).findFirst();
    }

    @Override
    public List<AuditEntry> findRecent(int limit) {
      List<AuditEntry> recent = new ArrayList<>(entries);
      java.util.Collections.reverse(recent);
      return recent.stream().limit(limit).toList();
    }
  }

  static final class Accounts implements UserAccountRepositoryPort {
    private final Map<String, UserAccount> byId = new LinkedHashMap<>();

    @Override
    public UserAccount save(UserAccount account) {
      byId.put(account.id(), account);
      return account;
    }

    @Override
    public List<UserAccount> findAll() {
      return List.copyOf(byId.values());
    }

    @Override
    public Optional<UserAccount> findById(String id) {
      return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
      return byId.values().stream().filter(a -> a.email().equals(email)).findFirst();
    }

    @Override
    public void deleteById(String id) {
      byId.remove(id);
    }
  }

  static final class Structure implements StructureRepositoryPort {
    private final Map<String, Vertical> verticals = new LinkedHashMap<>();
    private final Map<String, Team> teams = new LinkedHashMap<>();
    private final Map<String, Person> people = new LinkedHashMap<>();
    private final Map<String, Repository> repositories = new LinkedHashMap<>();
    private final Map<String, CommitterIdentity> identities = new LinkedHashMap<>();

    @Override
    public Vertical saveVertical(Vertical v) {
      verticals.put(v.id(), v);
      return v;
    }

    @Override
    public List<Vertical> findVerticals() {
      return new ArrayList<>(verticals.values());
    }

    @Override
    public Optional<Vertical> findVertical(String id) {
      return Optional.ofNullable(verticals.get(id));
    }

    @Override
    public void deleteVertical(String id) {
      verticals.remove(id);
    }

    @Override
    public Team saveTeam(Team t) {
      teams.put(t.id(), t);
      return t;
    }

    @Override
    public List<Team> findTeams() {
      return new ArrayList<>(teams.values());
    }

    @Override
    public Optional<Team> findTeam(String id) {
      return Optional.ofNullable(teams.get(id));
    }

    @Override
    public void deleteTeam(String id) {
      teams.remove(id);
    }

    @Override
    public Person savePerson(Person p) {
      people.put(p.id(), p);
      return p;
    }

    @Override
    public List<Person> findPeople() {
      return new ArrayList<>(people.values());
    }

    @Override
    public Optional<Person> findPerson(String id) {
      return Optional.ofNullable(people.get(id));
    }

    @Override
    public void deletePerson(String id) {
      people.remove(id);
    }

    @Override
    public Repository saveRepository(Repository r) {
      repositories.put(r.key(), r);
      return r;
    }

    @Override
    public List<Repository> findRepositories() {
      return new ArrayList<>(repositories.values());
    }

    @Override
    public Optional<Repository> findRepository(String key) {
      return Optional.ofNullable(repositories.get(key));
    }

    @Override
    public void deleteRepository(String key) {
      repositories.remove(key);
    }

    @Override
    public CommitterIdentity saveIdentity(CommitterIdentity i) {
      identities.put(i.identity(), i);
      return i;
    }

    @Override
    public List<CommitterIdentity> findIdentities() {
      return new ArrayList<>(identities.values());
    }

    @Override
    public Optional<CommitterIdentity> findIdentity(String identity) {
      return Optional.ofNullable(identities.get(identity));
    }
  }
}
