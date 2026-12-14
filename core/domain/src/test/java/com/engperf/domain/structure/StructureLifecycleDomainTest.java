package com.engperf.domain.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.engperf.domain.common.ConflictException;
import com.engperf.domain.metrics.MembershipResolver;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class StructureLifecycleDomainTest {

  private static final LocalDate JAN1 = LocalDate.of(2026, 1, 1);
  private static final LocalDate JUN30 = LocalDate.of(2026, 6, 30);
  private static final LocalDate JUL1 = LocalDate.of(2026, 7, 1);

  private static Person ana() {
    return Person.create("p:ana", "Ana", "ana@x.com", "t:checkout", JAN1);
  }

  @Test
  void leavingATeamKeepsThePastAndLeavesTheFutureWithoutATeam() {
    Person left = ana().leaveTeam(JUN30);

    assertThat(left.currentTeamId()).isEmpty();
    assertThat(left.isActive()).isTrue();
    assertThat(MembershipResolver.teamOn(left, JUN30)).contains("t:checkout");
    assertThat(MembershipResolver.teamOn(left, JUL1)).isEmpty();
  }

  @Test
  void leavingIsRefusedWithoutATeamOrBeforeTheMembershipStarted() {
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> ana().leaveTeam(JAN1.minusDays(1)));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> ana().leaveTeam(JUN30).leaveTeam(JUL1));
  }

  @Test
  void aPersonWithoutATeamCanJoinOneAfterThePreviousMembershipEnded() {
    Person left = ana().leaveTeam(JUN30);

    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> left.moveToTeam("t:sre", JUN30));
    Person joined = left.moveToTeam("t:sre", JUL1.plusDays(9));
    assertThat(joined.currentTeamId()).contains("t:sre");
    assertThat(MembershipResolver.teamOn(joined, JUL1)).isEmpty();
    assertThat(joined.memberships()).hasSize(2);
  }

  @Test
  void deactivatingClosesTheMembershipAndKeepsEveryPastOne() {
    Person moved = ana().moveToTeam("t:sre", JUL1);
    Person off = moved.deactivate(LocalDate.of(2026, 9, 30));

    assertThat(off.isActive()).isFalse();
    assertThat(off.deactivatedOn()).contains(LocalDate.of(2026, 9, 30));
    assertThat(off.currentTeamId()).isEmpty();
    assertThat(off.openMembership()).isEmpty();
    assertThat(MembershipResolver.teamOn(off, JUN30)).contains("t:checkout");
    assertThat(MembershipResolver.teamOn(off, LocalDate.of(2026, 9, 30))).contains("t:sre");
    assertThat(MembershipResolver.teamOn(off, LocalDate.of(2026, 10, 1))).isEmpty();
  }

  @Test
  void aDeactivatedPersonCannotJoinATeamUntilReactivated() {
    Person off = ana().deactivate(JUN30);

    assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> off.deactivate(JUL1));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> off.moveToTeam("t:sre", JUL1));
    assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> ana().reactivate());

    Person back = off.reactivate();
    assertThat(back.isActive()).isTrue();
    assertThat(back.currentTeamId()).isEmpty();
    assertThat(back.moveToTeam("t:sre", JUL1).currentTeamId()).contains("t:sre");
  }

  @Test
  void aPersonWithoutATeamCanBeDeactivated() {
    Person off = ana().leaveTeam(JUN30).deactivate(JUL1);
    assertThat(off.deactivatedOn()).contains(JUL1);
    assertThat(off.memberships()).hasSize(1);
  }

  @Test
  void aDeactivatedPersonNeverCarriesAnOpenMembership() {
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () ->
                new Person(
                    "p:x", "X", null, List.of(new TeamMembership("t:a", JAN1, null)), JUN30));
  }

  @Test
  void anArchivedTeamExistsOnlyForPeriodsThatStartUpToTheArchiveDate() {
    Team team = new Team("t:pix", "Pix", "v:labs", "p:ana", null);
    assertThat(team.isArchived()).isFalse();
    assertThat(team.existedFrom(JUL1)).isTrue();

    Team archived = team.archive(JUN30);
    assertThat(archived.isArchived()).isTrue();
    assertThat(archived.archivedOn()).isEqualTo(JUN30);
    assertThat(archived.existedFrom(JUN30)).isTrue();
    assertThat(archived.existedFrom(JAN1)).isTrue();
    assertThat(archived.existedFrom(JUL1)).isFalse();
    assertThat(archived.withManager(null).archivedOn()).isEqualTo(JUN30);
    assertThat(archived.rename("Pix 2").name()).isEqualTo("Pix 2");
    assertThat(archived.rename("Pix 2").archivedOn()).isEqualTo(JUN30);
    assertThat(archived.restore().isArchived()).isFalse();
  }

  @Test
  void anArchivedVerticalFollowsTheSameRule() {
    Vertical vertical = new Vertical("v:labs", "Labs", "p:ana");
    assertThat(vertical.existedFrom(JUL1)).isTrue();

    Vertical archived = vertical.archive(JUN30);
    assertThat(archived.isArchived()).isTrue();
    assertThat(archived.existedFrom(JUN30)).isTrue();
    assertThat(archived.existedFrom(JUL1)).isFalse();
    assertThat(archived.withManager("p:b").archivedOn()).isEqualTo(JUN30);
    assertThat(archived.rename("Lab").name()).isEqualTo("Lab");
    assertThat(archived.restore().isArchived()).isFalse();
  }
}
