package com.engperf.application.structure;

import static com.engperf.application.structure.LifecycleFixture.ADMIN;
import static com.engperf.application.structure.LifecycleFixture.JAN1;
import static com.engperf.application.structure.LifecycleFixture.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.engperf.application.port.inbound.PersonLifecycleUseCase.ManagerChange;
import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.common.ConflictException;
import com.engperf.domain.metrics.MembershipResolver;
import com.engperf.domain.structure.Person;
import java.time.LocalDate;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PersonLifecycleServiceTest {

  private static final LocalDate NOV30 = LocalDate.of(2026, 11, 30);

  private LifecycleFixture fx;
  private PersonLifecycleService service;

  @BeforeEach
  void setUp() {
    fx = new LifecycleFixture();
    service = new PersonLifecycleService(fx.structure, fx.accounts, fx.audit, fx.clock);
  }

  @Test
  void leavingATeamEndsTheMembershipOnTheGivenDayAndIsRecorded() {
    AuditEntry entry = service.leaveTeam(ADMIN, "p:bruno", NOV30, ManagerChange.keep());

    Person bruno = fx.person("p:bruno");
    assertThat(bruno.currentTeamId()).isEmpty();
    assertThat(MembershipResolver.teamOn(bruno, NOV30)).contains("t:checkout");
    assertThat(MembershipResolver.teamOn(bruno, NOV30.plusDays(1))).isEmpty();
    assertThat(entry.action()).isEqualTo("person.leave-team");
    assertThat(entry.actorName()).isEqualTo("Admin Root");
    assertThat(entry.targetName()).isEqualTo("Bruno");
    assertThat(entry.detail()).isEqualTo("Saiu de Checkout · último dia 30/11/2026");
    assertThat(fx.audit.undoable(entry)).isTrue();
  }

  @Test
  void theLastDayDefaultsToTodayAndCannotBeInTheFuture() {
    service.leaveTeam(ADMIN, "p:bruno", null, null);
    assertThat(fx.person("p:bruno").memberships().get(0).end()).isEqualTo(TODAY);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> service.leaveTeam(ADMIN, "p:carla", TODAY.plusDays(1), null));
    assertThat(fx.person("p:carla").currentTeamId()).contains("t:antifraude");
  }

  @Test
  void leavingKeepsTheManagerRoleUnlessTheAdminHandsItOver() {
    service.leaveTeam(ADMIN, "p:ana", NOV30, ManagerChange.keep());
    assertThat(fx.team("t:checkout").managerId()).isEqualTo("p:ana");

    fx = new LifecycleFixture();
    service = new PersonLifecycleService(fx.structure, fx.accounts, fx.audit, fx.clock);
    AuditEntry entry = service.leaveTeam(ADMIN, "p:ana", NOV30, new ManagerChange(true, "p:bruno"));
    assertThat(fx.team("t:checkout").managerId()).isEqualTo("p:bruno");
    assertThat(entry.detail()).endsWith(" · gestor: Bruno");

    fx = new LifecycleFixture();
    service = new PersonLifecycleService(fx.structure, fx.accounts, fx.audit, fx.clock);
    entry = service.leaveTeam(ADMIN, "p:ana", NOV30, new ManagerChange(true, null));
    assertThat(fx.team("t:checkout").managerId()).isNull();
    assertThat(entry.detail()).endsWith(" · gestor: sem gestor");
  }

  @Test
  void aManagerChangeIsIgnoredWhenThePersonDoesNotManageTheTeam() {
    service.leaveTeam(ADMIN, "p:bruno", NOV30, new ManagerChange(true, "p:carla"));
    assertThat(fx.team("t:checkout").managerId()).isEqualTo("p:ana");
  }

  @Test
  void theReplacementManagerMustBeAnotherActivePerson() {
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () -> service.leaveTeam(ADMIN, "p:ana", NOV30, new ManagerChange(true, "p:ana")));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> service.leaveTeam(ADMIN, "p:ana", NOV30, new ManagerChange(true, "p:ghost")));
    // A refused hand-over leaves the person where they were.
    assertThat(fx.person("p:ana").currentTeamId()).contains("t:checkout");
  }

  @Test
  void leavingIsRefusedForSomeoneWithoutATeamOrUnknown() {
    service.leaveTeam(ADMIN, "p:bruno", NOV30, null);
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.leaveTeam(ADMIN, "p:bruno", TODAY, null));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> service.leaveTeam(ADMIN, "p:ghost", TODAY, null));
  }

  @Test
  void movingKeepsThePastOnTheOldTeamAndCanHandOverTheManagement() {
    AuditEntry entry =
        service.move(ADMIN, "p:ana", "t:sre", NOV30, new ManagerChange(true, "p:bruno"));

    Person ana = fx.person("p:ana");
    assertThat(ana.currentTeamId()).contains("t:sre");
    assertThat(MembershipResolver.teamOn(ana, NOV30.minusDays(1))).contains("t:checkout");
    assertThat(fx.team("t:checkout").managerId()).isEqualTo("p:bruno");
    assertThat(entry.action()).isEqualTo("person.move");
    assertThat(entry.detail()).isEqualTo("Checkout → SRE · a partir de 30/11/2026 · gestor: Bruno");
  }

  @Test
  void movingIsRefusedToTheSameTeamAnArchivedTeamOrAnUnknownOne() {
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.move(ADMIN, "p:ana", "t:checkout", NOV30, null));
    fx.structure.saveTeam(fx.team("t:sre").archive(NOV30));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.move(ADMIN, "p:ana", "t:sre", TODAY, null));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> service.move(ADMIN, "p:ana", "t:ghost", TODAY, null));
  }

  @Test
  void aPersonWithoutATeamJoinsOneAndTheGapStaysUnattributed() {
    service.leaveTeam(ADMIN, "p:bruno", LocalDate.of(2026, 10, 31), null);
    AuditEntry entry = service.move(ADMIN, "p:bruno", "t:sre", NOV30, null);

    Person bruno = fx.person("p:bruno");
    assertThat(entry.action()).isEqualTo("person.join-team");
    assertThat(entry.detail()).isEqualTo("Entrou em SRE · a partir de 30/11/2026");
    assertThat(MembershipResolver.teamOn(bruno, LocalDate.of(2026, 11, 15))).isEmpty();
    assertThat(MembershipResolver.teamOn(bruno, NOV30)).contains("t:sre");
  }

  @Test
  void deactivatingEndsTheMembershipDisablesTheAccountAndHandsOverEveryRole() {
    AuditEntry entry =
        service.deactivate(ADMIN, "p:ana", NOV30, true, Map.of("t:checkout", "p:bruno"));

    Person ana = fx.person("p:ana");
    assertThat(ana.isActive()).isFalse();
    assertThat(ana.deactivatedOn()).contains(NOV30);
    assertThat(MembershipResolver.teamOn(ana, NOV30)).contains("t:checkout");
    assertThat(fx.team("t:checkout").managerId()).isEqualTo("p:bruno");
    assertThat(fx.structure.findVertical("v:pag").orElseThrow().managerId()).isNull();
    assertThat(fx.accounts.findById("u:ana").orElseThrow().status())
        .isEqualTo(AccountStatus.DISABLED);
    assertThat(entry.detail())
        .isEqualTo("Último dia: 30/11/2026 · conta desativada junto · deixou a gestão");
    // The identity stays linked: it is what keeps the past attributed.
    assertThat(fx.structure.findIdentity("ana@x.com").orElseThrow().personId()).isEqualTo("p:ana");
  }

  @Test
  void deactivatingCanKeepTheAccountAndWritesNothingWhenAReplacementIsInvalid() {
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () -> service.deactivate(ADMIN, "p:ana", NOV30, true, Map.of("v:pag", "p:ana")));
    assertThat(fx.person("p:ana").isActive()).isTrue();
    assertThat(fx.accounts.findById("u:ana").orElseThrow().status())
        .isEqualTo(AccountStatus.ACTIVE);

    AuditEntry entry = service.deactivate(ADMIN, "p:ana", null, false, null);
    assertThat(fx.accounts.findById("u:ana").orElseThrow().status())
        .isEqualTo(AccountStatus.ACTIVE);
    assertThat(fx.team("t:checkout").managerId()).isNull();
    assertThat(entry.detail()).isEqualTo("Último dia: 14/12/2026 · deixou a gestão");
  }

  @Test
  void undoingADeactivationBringsBackTheMembershipTheRolesAndTheAccount() {
    AuditEntry entry =
        service.deactivate(ADMIN, "p:ana", NOV30, true, Map.of("t:checkout", "p:bruno"));

    AuditEntry undone = fx.audit.undo(ADMIN, entry.id());

    assertThat(fx.person("p:ana").isActive()).isTrue();
    assertThat(fx.person("p:ana").currentTeamId()).contains("t:checkout");
    assertThat(fx.team("t:checkout").managerId()).isEqualTo("p:ana");
    assertThat(fx.structure.findVertical("v:pag").orElseThrow().managerId()).isEqualTo("p:ana");
    assertThat(fx.accounts.findById("u:ana").orElseThrow().status())
        .isEqualTo(AccountStatus.ACTIVE);
    assertThat(undone.action()).isEqualTo("undo");
    assertThat(undone.detail()).startsWith("Desfez: Último dia: 30/11/2026");
  }

  @Test
  void reactivatingBringsThePersonBackWithOrWithoutATeam() {
    service.deactivate(ADMIN, "p:bruno", LocalDate.of(2026, 10, 31), true, null);

    AuditEntry noTeam = service.reactivate(ADMIN, "p:bruno", " ", null);
    assertThat(fx.person("p:bruno").isActive()).isTrue();
    assertThat(fx.person("p:bruno").currentTeamId()).isEmpty();
    assertThat(noTeam.detail()).isEqualTo("Sem time");

    service.deactivate(ADMIN, "p:carla", LocalDate.of(2026, 10, 31), true, null);
    AuditEntry withTeam = service.reactivate(ADMIN, "p:carla", "t:sre", NOV30);
    assertThat(fx.person("p:carla").currentTeamId()).contains("t:sre");
    assertThat(withTeam.detail()).isEqualTo("Entrou em SRE em 30/11/2026");

    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.reactivate(ADMIN, "p:ana", null, null));
  }

  @Test
  void aPersonWithAttributedHistoryCannotBeDeleted() {
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.delete(ADMIN, "p:ana"));
    assertThat(fx.structure.findPerson("p:ana")).isPresent();
  }

  @Test
  void deletingAMistakenPersonClearsWhatPointedAtThemAndCannotBeUndone() {
    fx.structure.saveTeam(fx.team("t:sre").withManager("p:novo"));
    fx.structure.saveVertical(
        fx.structure.findVertical("v:plat").orElseThrow().withManager("p:novo"));
    fx.accounts.save(
        new com.engperf.domain.account.UserAccount(
            "u:novo",
            "Novo",
            "novo@x.com",
            com.engperf.domain.account.Role.CONTRIBUTOR,
            AccountStatus.ACTIVE,
            "p:novo",
            "h"));

    AuditEntry entry = service.delete(ADMIN, "p:novo");

    assertThat(fx.structure.findPerson("p:novo")).isEmpty();
    assertThat(fx.team("t:sre").managerId()).isNull();
    assertThat(fx.structure.findVertical("v:plat").orElseThrow().managerId()).isNull();
    assertThat(fx.accounts.findById("u:novo").orElseThrow().personId()).isNull();
    assertThat(entry.action()).isEqualTo("person.delete");
    assertThat(fx.audit.undoable(entry)).isFalse();
    assertThat(JAN1).isBefore(TODAY);
  }
}
