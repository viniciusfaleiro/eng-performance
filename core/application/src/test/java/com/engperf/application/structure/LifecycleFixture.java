package com.engperf.application.structure;

import com.engperf.application.audit.AuditTrail;
import com.engperf.application.port.inbound.AdminAuditUseCase.Actor;
import com.engperf.application.port.outbound.AuditPort;
import com.engperf.application.port.outbound.EventStorePort;
import com.engperf.application.port.outbound.UserAccountRepositoryPort;
import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.account.Role;
import com.engperf.domain.account.UserAccount;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.structure.CommitterIdentity;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A small organization for the removal tests: two verticals, three teams, four people, one
 * repository, a few events — with in-memory ports and a clock that the test can move.
 */
final class LifecycleFixture {

  static final LocalDate JAN1 = LocalDate.of(2026, 1, 1);
  static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
  static final Actor ADMIN = new Actor("u:admin", "Admin Root");

  final FakeStructureRepository structure = new FakeStructureRepository();
  final Accounts accounts = new Accounts();
  final Audit auditLog = new Audit();
  final Events events = new Events();
  final MovableClock clock = new MovableClock(Instant.parse("2026-12-14T12:00:00Z"));
  final AuditTrail audit = new AuditTrail(auditLog, structure, accounts, clock);

  LifecycleFixture() {
    structure.saveVertical(new Vertical("v:pag", "Pagamentos", "p:ana"));
    structure.saveVertical(new Vertical("v:plat", "Plataforma", null));
    structure.saveTeam(new Team("t:checkout", "Checkout", "v:pag", "p:ana", null));
    structure.saveTeam(new Team("t:antifraude", "Antifraude", "v:pag", null, null));
    structure.saveTeam(new Team("t:sre", "SRE", "v:plat", null, null));
    structure.savePerson(Person.create("p:ana", "Ana", "ana@x.com", "t:checkout", JAN1));
    structure.savePerson(Person.create("p:bruno", "Bruno", "bruno@x.com", "t:checkout", JAN1));
    structure.savePerson(Person.create("p:carla", "Carla", null, "t:antifraude", JAN1));
    structure.savePerson(Person.create("p:novo", "Novo", null, "t:sre", JAN1));
    structure.saveRepository(new Repository("checkout-api", "org", "Pag", "t:checkout", null));
    structure.saveIdentity(new CommitterIdentity("ana@x.com", "Ana", "p:ana", 3));
    structure.saveIdentity(new CommitterIdentity("bruno@x.com", "Bruno", "p:bruno", 3));
    accounts.save(
        new UserAccount(
            "u:ana", "Ana", "ana@x.com", Role.MANAGER, AccountStatus.ACTIVE, "p:ana", "h"));
  }

  Person person(String id) {
    return structure.findPerson(id).orElseThrow();
  }

  Team team(String id) {
    return structure.findTeam(id).orElseThrow();
  }

  static RawEvent event(String id, EventType type, LocalDate day, String repo, String identity) {
    return new RawEvent(
        id,
        type,
        day.atStartOfDay(ZoneOffset.UTC).toInstant(),
        repo,
        identity,
        1.0,
        null,
        false,
        Map.of());
  }

  /** A clock whose instant a test can advance. */
  static final class MovableClock extends Clock {
    private Instant now;

    MovableClock(Instant now) {
      this.now = now;
    }

    void advanceMinutes(long minutes) {
      now = now.plusSeconds(minutes * 60);
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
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

  static final class Audit implements AuditPort {
    final List<AuditEntry> entries = new ArrayList<>();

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

  static final class Events implements EventStorePort {
    final List<RawEvent> all = new ArrayList<>();

    @Override
    public void saveAll(Collection<RawEvent> batch) {
      all.addAll(batch);
    }

    @Override
    public List<RawEvent> findByTypeBetween(EventType type, Instant from, Instant to) {
      return findByType(type);
    }

    @Override
    public List<RawEvent> findByType(EventType type) {
      return all.stream().filter(e -> e.type() == type).toList();
    }

    @Override
    public Set<String> parentWorkItemIds() {
      return Set.of();
    }

    @Override
    public long count() {
      return all.size();
    }
  }
}
