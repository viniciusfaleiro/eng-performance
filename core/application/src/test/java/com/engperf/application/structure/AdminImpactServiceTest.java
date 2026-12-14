package com.engperf.application.structure;

import static com.engperf.application.structure.LifecycleFixture.JAN1;
import static com.engperf.application.structure.LifecycleFixture.TODAY;
import static com.engperf.application.structure.LifecycleFixture.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.engperf.application.port.inbound.AdminImpactUseCase.Managed;
import com.engperf.application.port.inbound.AdminImpactUseCase.Member;
import com.engperf.application.port.inbound.AdminImpactUseCase.PersonImpact;
import com.engperf.application.port.inbound.AdminImpactUseCase.RepositoryImpact;
import com.engperf.application.port.inbound.AdminImpactUseCase.TeamImpact;
import com.engperf.application.port.inbound.AdminImpactUseCase.VerticalImpact;
import com.engperf.domain.metrics.EventType;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdminImpactServiceTest {

  private static final LocalDate JUL1 = LocalDate.of(2026, 7, 1);
  private static final LocalDate NOV30 = LocalDate.of(2026, 11, 30);

  private LifecycleFixture fx;
  private AdminImpactService service;

  @BeforeEach
  void setUp() {
    fx = new LifecycleFixture();
    // Ana: Checkout until 30/06, SRE from 01/07.
    fx.structure.savePerson(fx.person("p:ana").moveToTeam("t:sre", JUL1));
    fx.events.saveAll(
        List.of(
            event("c1", EventType.COMMIT, LocalDate.of(2026, 3, 10), "checkout-api", "ana@x.com"),
            event("c2", EventType.COMMIT, LocalDate.of(2026, 8, 10), "infra", "ana@x.com"),
            event("c3", EventType.PR, NOV30, "infra", "ana@x.com"),
            event("c4", EventType.COMMIT, LocalDate.of(2026, 12, 5), "infra", "ana@x.com"),
            event("c5", EventType.COMMIT, LocalDate.of(2025, 12, 1), "infra", "ana@x.com"),
            event("b1", EventType.COMMIT, LocalDate.of(2026, 12, 1), "checkout-api", "bruno@x.com"),
            event("d1", EventType.DEPLOY, LocalDate.of(2026, 12, 2), "Checkout-API", null),
            event("x1", EventType.COMMIT, LocalDate.of(2026, 12, 2), "other", "bot@ci")));
    service = new AdminImpactService(fx.structure, fx.events, fx.accounts, fx.clock);
  }

  @Test
  void countsWhatStaysAndWhatChangesOwnerForAPersonOnADate() {
    PersonImpact impact = service.person("p:ana", NOV30);

    assertThat(impact.teamId()).isEqualTo("t:sre");
    assertThat(impact.teamName()).isEqualTo("SRE");
    assertThat(impact.memberSince()).isEqualTo(JUL1);
    // c5 predates every membership: it was never attributed, so it is not counted.
    assertThat(impact.eventsTotal()).isEqualTo(4);
    assertThat(impact.eventsKept()).isEqualTo(2);
    assertThat(impact.eventsAfter()).isEqualTo(1);
    assertThat(impact.stays()).hasSize(2);
    assertThat(impact.stays().get(0).teamName()).isEqualTo("Checkout");
    assertThat(impact.stays().get(0).events()).isEqualTo(1);
    assertThat(impact.stays().get(0).end()).isEqualTo(JUL1.minusDays(1));
    assertThat(impact.stays().get(1).events()).isEqualTo(3);
    assertThat(impact.identities()).containsExactly("ana@x.com");
    assertThat(impact.manages())
        .containsExactly(
            new Managed("t:checkout", "Checkout", "team"),
            new Managed("v:pag", "Pagamentos", "vertical"));
    assertThat(impact.account().email()).isEqualTo("ana@x.com");
    assertThat(impact.account().role()).isEqualTo("manager");
    assertThat(impact.account().status()).isEqualTo("active");
    assertThat(impact.deletable()).isFalse();
  }

  @Test
  void aPersonWithNothingAttributedIsDeletable() {
    PersonImpact impact = service.person("p:novo", null);

    assertThat(impact.date()).isEqualTo(TODAY);
    assertThat(impact.eventsTotal()).isZero();
    assertThat(impact.identities()).isEmpty();
    assertThat(impact.account()).isNull();
    assertThat(impact.manages()).isEmpty();
    assertThat(impact.deletable()).isTrue();
    assertThat(impact.memberSince()).isEqualTo(JAN1);
  }

  @Test
  void aPersonWithoutATeamHasNothingToMove() {
    fx.structure.savePerson(fx.person("p:bruno").leaveTeam(NOV30));

    PersonImpact impact = service.person("p:bruno", TODAY);

    assertThat(impact.teamId()).isNull();
    assertThat(impact.eventsTotal()).isZero(); // b1 is after the last day
    assertThat(impact.eventsKept()).isZero();
    assertThat(impact.eventsAfter()).isZero();
  }

  @Test
  void countsATeamByPersonFirstAndByRepositoryForWhatHasNoPerson() {
    TeamImpact impact = service.team("t:checkout", LocalDate.of(2026, 12, 1));

    assertThat(impact.name()).isEqualTo("Checkout");
    assertThat(impact.verticalName()).isEqualTo("Pagamentos");
    assertThat(impact.managerName()).isEqualTo("Ana");
    // c1 (Ana, while in Checkout) + b1 (Bruno) up to the date; d1 (deploy by repository) after.
    assertThat(impact.eventsKept()).isEqualTo(2);
    assertThat(impact.eventsAfter()).isEqualTo(1);
    assertThat(impact.members()).containsExactly(new Member("p:bruno", "Bruno"));
    assertThat(impact.repositories()).hasSize(1);
    assertThat(impact.repositories().get(0).key()).isEqualTo("checkout-api");
    assertThat(impact.repositories().get(0).events()).isEqualTo(3);
    assertThat(service.team("t:antifraude", null).managerName()).isNull();
  }

  @Test
  void listsTheActiveTeamsThatBlockArchivingAVertical() {
    fx.structure.saveTeam(fx.team("t:antifraude").archive(NOV30));

    VerticalImpact impact = service.vertical("v:pag");

    assertThat(impact.name()).isEqualTo("Pagamentos");
    assertThat(impact.managerName()).isEqualTo("Ana");
    assertThat(impact.activeTeams()).containsExactly(new Member("t:checkout", "Checkout"));
  }

  @Test
  void countsWhatARepositoryCarriesIncludingTheDeploysThatLeaveDora() {
    RepositoryImpact impact = service.repository("checkout-api");

    assertThat(impact.teamName()).isEqualTo("Checkout");
    assertThat(impact.events()).isEqualTo(3);
    assertThat(impact.deploys()).isEqualTo(1);
  }

  @Test
  void unknownTargetsAreNotFound() {
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> service.person("p:ghost", null));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> service.team("t:ghost", null));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> service.vertical("v:ghost"));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> service.repository("ghost"));
  }
}
