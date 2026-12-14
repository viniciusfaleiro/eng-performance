package com.engperf.domain.audit;

import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.util.List;

/**
 * The state of everything a change touched, as it was just before the change. Undoing writes these
 * back; nothing that the change did not touch is part of it.
 */
public record UndoSnapshot(
    List<Person> people,
    List<Team> teams,
    List<Vertical> verticals,
    List<Repository> repositories,
    List<AccountState> accounts) {
  public UndoSnapshot {
    people = List.copyOf(people);
    teams = List.copyOf(teams);
    verticals = List.copyOf(verticals);
    repositories = List.copyOf(repositories);
    accounts = List.copyOf(accounts);
  }

  /** The status a login account had before the change. */
  public record AccountState(String accountId, AccountStatus status) {}
}
