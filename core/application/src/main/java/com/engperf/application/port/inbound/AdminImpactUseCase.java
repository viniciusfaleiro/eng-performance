package com.engperf.application.port.inbound;

import java.time.LocalDate;
import java.util.List;

/**
 * Inbound port: what a removal is about to change, counted on the real data, so the Admin can show
 * the consequences before the change is confirmed. Purely a read.
 */
public interface AdminImpactUseCase {

  /** A team or vertical a person manages. */
  record Managed(String id, String name, String level) {}

  /** A person's stay on a team, with the events attributed to the team through it. */
  record Stay(String teamId, String teamName, LocalDate start, LocalDate end, long events) {}

  /** The login account linked to a person. */
  record LinkedAccount(String id, String email, String role, String status) {}

  /**
   * @param eventsTotal events attributed to a team through the person, over all memberships
   * @param eventsKept events of the current membership up to {@code date}: they stay with the team
   * @param eventsAfter events of the current membership after {@code date}: they change owner
   * @param deletable whether the person can be deleted (nothing is attributed to them)
   */
  record PersonImpact(
      String personId,
      String name,
      LocalDate date,
      String teamId,
      String teamName,
      LocalDate memberSince,
      long eventsTotal,
      long eventsKept,
      long eventsAfter,
      List<Stay> stays,
      List<String> identities,
      List<Managed> manages,
      LinkedAccount account,
      boolean deletable) {

    public PersonImpact {
      stays = List.copyOf(stays);
      identities = List.copyOf(identities);
      manages = List.copyOf(manages);
    }
  }

  /** A member of a team. */
  record Member(String id, String name) {}

  /** A repository of a team, with the events it carries. */
  record RepositoryLoad(String key, long events) {}

  /**
   * @param eventsKept events attributed to the team up to {@code date}
   * @param eventsAfter events attributed to the team after {@code date}
   */
  record TeamImpact(
      String teamId,
      String name,
      String verticalName,
      LocalDate date,
      String managerName,
      long eventsKept,
      long eventsAfter,
      List<Member> members,
      List<RepositoryLoad> repositories) {

    public TeamImpact {
      members = List.copyOf(members);
      repositories = List.copyOf(repositories);
    }
  }

  /**
   * @param activeTeams teams that block archiving the vertical
   */
  record VerticalImpact(
      String verticalId, String name, String managerName, List<Member> activeTeams) {

    public VerticalImpact {
      activeTeams = List.copyOf(activeTeams);
    }
  }

  /**
   * @param deploys deploy events, which leave the team's DORA when the repository is removed
   */
  record RepositoryImpact(String key, String teamId, String teamName, long events, long deploys) {}

  PersonImpact person(String personId, LocalDate date);

  TeamImpact team(String teamId, LocalDate date);

  VerticalImpact vertical(String verticalId);

  RepositoryImpact repository(String key);
}
