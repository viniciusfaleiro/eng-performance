package com.engperf.application.structure;

import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.domain.common.ConflictException;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Team;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.NoSuchElementException;

/** Checks shared by the operations that take people and nodes out of the structure. */
final class LifecycleRules {

  private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final StructureRepositoryPort structure;
  private final Clock clock;

  LifecycleRules(StructureRepositoryPort structure, Clock clock) {
    this.structure = structure;
    this.clock = clock;
  }

  LocalDate today() {
    return LocalDate.now(clock);
  }

  /** A removal can be dated in the past, never scheduled: the date defaults to today. */
  LocalDate pastOrToday(LocalDate date) {
    LocalDate resolved = date == null ? today() : date;
    if (resolved.isAfter(today())) {
      throw new IllegalArgumentException("date must not be in the future");
    }
    return resolved;
  }

  Person person(String id) {
    return structure
        .findPerson(id)
        .orElseThrow(() -> new NoSuchElementException("person not found: " + id));
  }

  Team team(String id) {
    return structure
        .findTeam(id)
        .orElseThrow(() -> new NoSuchElementException("team not found: " + id));
  }

  /** A team people or repositories can be sent to: it exists and is not archived. */
  Team destination(String id) {
    Team team =
        structure
            .findTeam(id)
            .orElseThrow(() -> new IllegalArgumentException("team not found: " + id));
    if (team.isArchived()) {
      throw new ConflictException("team is archived: " + team.name());
    }
    return team;
  }

  /** Who takes over a management role: an active person other than the one leaving it. */
  String replacement(String managerId, String leavingPersonId) {
    if (managerId == null || managerId.isBlank()) {
      return null;
    }
    Person manager =
        structure
            .findPerson(managerId.strip())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "manager is not a registered person: " + managerId));
    if (!manager.isActive() || manager.id().equals(leavingPersonId)) {
      throw new ConflictException("manager must be another active person");
    }
    return manager.id();
  }

  String personName(String id) {
    return id == null ? "sem gestor" : structure.findPerson(id).map(Person::name).orElse(id);
  }

  static String br(LocalDate date) {
    return BR.format(date);
  }
}
