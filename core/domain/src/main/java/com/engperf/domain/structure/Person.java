package com.engperf.domain.structure;

import com.engperf.domain.common.ConflictException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Bottom level of the hierarchy. A Person belongs to exactly one team at a time through an open
 * {@link TeamMembership}; moving teams preserves history (as-of-event). Immutable — mutating
 * operations return a new instance.
 */
public final class Person {

  private final String id;
  private final String name;
  private final String email;
  private final List<TeamMembership> memberships;
  private final LocalDate deactivatedOn;

  public Person(String id, String name, String email, List<TeamMembership> memberships) {
    this(id, name, email, memberships, null);
  }

  /**
   * @param deactivatedOn last day the person counted as part of engineering, or {@code null} while
   *     active. A deactivated person keeps every past membership, so history stays attributed.
   */
  public Person(
      String id,
      String name,
      String email,
      List<TeamMembership> memberships,
      LocalDate deactivatedOn) {
    this.id = Validation.text(id, "person id");
    this.name = Validation.text(name, "person name");
    this.email = Validation.optional(email);
    List<TeamMembership> copy =
        new ArrayList<>(Objects.requireNonNull(memberships, "memberships must not be null"));
    if (copy.stream().filter(TeamMembership::isOpen).count() > 1) {
      throw new ConflictException("person must have at most one open membership");
    }
    if (deactivatedOn != null && copy.stream().anyMatch(TeamMembership::isOpen)) {
      throw new ConflictException("a deactivated person must not have an open membership");
    }
    this.memberships = List.copyOf(copy);
    this.deactivatedOn = deactivatedOn;
  }

  /** Creates a person with a single open membership starting on {@code effectiveDate}. */
  public static Person create(
      String id, String name, String email, String teamId, LocalDate effectiveDate) {
    Objects.requireNonNull(effectiveDate, "effective date must not be null");
    return new Person(id, name, email, List.of(new TeamMembership(teamId, effectiveDate, null)));
  }

  public String id() {
    return id;
  }

  public String name() {
    return name;
  }

  public Optional<String> email() {
    return Optional.ofNullable(email);
  }

  public List<TeamMembership> memberships() {
    return memberships;
  }

  public Optional<String> currentTeamId() {
    return memberships.stream()
        .filter(TeamMembership::isOpen)
        .map(TeamMembership::teamId)
        .findFirst();
  }

  public Optional<LocalDate> deactivatedOn() {
    return Optional.ofNullable(deactivatedOn);
  }

  public boolean isActive() {
    return deactivatedOn == null;
  }

  /** The open membership, if the person is on a team today. */
  public Optional<TeamMembership> openMembership() {
    return memberships.stream().filter(TeamMembership::isOpen).findFirst();
  }

  /**
   * Takes the person off their team: closes the open membership on {@code lastDay} without opening
   * another. Past periods stay with the team; later work resolves to no team (unattributed).
   */
  public Person leaveTeam(LocalDate lastDay) {
    Objects.requireNonNull(lastDay, "last day must not be null");
    if (openMembership().isEmpty()) {
      throw new ConflictException("person is not on a team");
    }
    return new Person(id, name, email, closeOpen(lastDay), deactivatedOn);
  }

  /**
   * Deactivates the person as of {@code lastDay}: closes the open membership (if any) and marks the
   * date. Nothing in the past changes — every closed membership is kept.
   */
  public Person deactivate(LocalDate lastDay) {
    Objects.requireNonNull(lastDay, "last day must not be null");
    if (!isActive()) {
      throw new ConflictException("person is already deactivated");
    }
    return new Person(id, name, email, closeOpen(lastDay), lastDay);
  }

  /** Reactivates the person, with no team until one is assigned. */
  public Person reactivate() {
    if (isActive()) {
      throw new ConflictException("person is not deactivated");
    }
    return new Person(id, name, email, memberships, null);
  }

  private List<TeamMembership> closeOpen(LocalDate lastDay) {
    List<TeamMembership> next = new ArrayList<>();
    for (TeamMembership m : memberships) {
      if (m.isOpen()) {
        if (lastDay.isBefore(m.start())) {
          throw new ConflictException("last day must not be before the membership start");
        }
        next.add(new TeamMembership(m.teamId(), m.start(), lastDay));
      } else {
        next.add(m);
      }
    }
    return next;
  }

  /**
   * Moves the person to a new team effective on the given date: closes the open membership on the
   * day before and opens a new one, keeping past periods on the previous team.
   */
  public Person moveToTeam(String newTeamId, LocalDate effectiveDate) {
    Validation.text(newTeamId, "team id");
    Objects.requireNonNull(effectiveDate, "effective date must not be null");
    if (!isActive()) {
      throw new ConflictException("a deactivated person cannot join a team");
    }
    List<TeamMembership> next = new ArrayList<>();
    for (TeamMembership m : memberships) {
      if (!m.isOpen() && !effectiveDate.isAfter(m.end())) {
        throw new ConflictException("effective date must be after the previous membership end");
      }
      if (m.isOpen()) {
        if (!effectiveDate.isAfter(m.start())) {
          throw new ConflictException("effective date must be after the current membership start");
        }
        next.add(new TeamMembership(m.teamId(), m.start(), effectiveDate.minusDays(1)));
      } else {
        next.add(m);
      }
    }
    next.add(new TeamMembership(newTeamId, effectiveDate, null));
    return new Person(id, name, email, next, null);
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof Person other && id.equals(other.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }

  @Override
  public String toString() {
    return "Person[id=" + id + ", name=" + name + "]";
  }
}
