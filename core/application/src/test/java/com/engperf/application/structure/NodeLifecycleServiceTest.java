package com.engperf.application.structure;

import static com.engperf.application.structure.LifecycleFixture.ADMIN;
import static com.engperf.application.structure.LifecycleFixture.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.engperf.application.port.inbound.NodeLifecycleUseCase.ArchivePlan;
import com.engperf.domain.audit.AuditEntry;
import com.engperf.domain.common.ConflictException;
import com.engperf.domain.metrics.MembershipResolver;
import com.engperf.domain.structure.Person;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NodeLifecycleServiceTest {

  private static final LocalDate NOV30 = LocalDate.of(2026, 11, 30);

  private LifecycleFixture fx;
  private NodeLifecycleService service;

  @BeforeEach
  void setUp() {
    fx = new LifecycleFixture();
    service = new NodeLifecycleService(fx.structure, fx.audit, fx.clock);
  }

  @Test
  void renamingKeepsTheIdAndRecordsTheOldName() {
    AuditEntry team = service.renameTeam(ADMIN, "t:checkout", "Checkout Web");
    AuditEntry vertical = service.renameVertical(ADMIN, "v:pag", "Meios de Pagamento");

    assertThat(fx.team("t:checkout").name()).isEqualTo("Checkout Web");
    assertThat(team.targetName()).isEqualTo("Checkout Web");
    assertThat(team.detail()).isEqualTo("Antes: Checkout");
    assertThat(fx.structure.findVertical("v:pag").orElseThrow().name())
        .isEqualTo("Meios de Pagamento");
    assertThat(vertical.detail()).isEqualTo("Antes: Pagamentos");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> service.renameTeam(ADMIN, "t:checkout", " "));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> service.renameVertical(ADMIN, "v:ghost", "X"));
  }

  @Test
  void archivingMovesTheMembersTheNextDayAndKeepsTheRepositoriesByDefault() {
    AuditEntry entry =
        service.archiveTeam(ADMIN, "t:checkout", NOV30, new ArchivePlan("t:antifraude", null));

    assertThat(fx.team("t:checkout").archivedOn()).isEqualTo(NOV30);
    Person bruno = fx.person("p:bruno");
    assertThat(bruno.currentTeamId()).contains("t:antifraude");
    assertThat(MembershipResolver.teamOn(bruno, NOV30)).contains("t:checkout");
    assertThat(MembershipResolver.teamOn(bruno, NOV30.plusDays(1))).contains("t:antifraude");
    assertThat(fx.structure.findRepository("checkout-api").orElseThrow().teamId())
        .isEqualTo("t:checkout");
    assertThat(entry.detail())
        .isEqualTo(
            "Arquivado a partir de 30/11/2026 · 2 pessoas para Antifraude"
                + " · 1 repositório mantido no time");
  }

  @Test
  void archivingCanLeaveTheMembersWithoutATeamAndMoveTheRepositories() {
    AuditEntry entry =
        service.archiveTeam(ADMIN, "t:checkout", null, new ArchivePlan(null, "t:sre"));

    assertThat(fx.team("t:checkout").archivedOn()).isEqualTo(TODAY);
    assertThat(fx.person("p:ana").currentTeamId()).isEmpty();
    assertThat(fx.structure.findRepository("checkout-api").orElseThrow().teamId())
        .isEqualTo("t:sre");
    assertThat(entry.detail())
        .isEqualTo(
            "Arquivado a partir de 14/12/2026 · 2 pessoas sem time · 1 repositório para SRE");
  }

  @Test
  void anArchivedTeamLeavesTheTreeAndStopsTakingPeople() {
    service.archiveTeam(ADMIN, "t:checkout", NOV30, null);
    StructureService structure = new StructureService(fx.structure);

    TreeNode pagamentos = structure.tree().children().get(0);
    assertThat(pagamentos.children()).extracting(TreeNode::id).containsExactly("t:antifraude");
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> structure.createPerson("Zé", null, "t:checkout", TODAY));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> structure.movePerson("p:carla", "t:checkout", TODAY));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () ->
                new RepositoryService(fx.structure)
                    .register("novo-repo", "org", "Pag", "t:checkout", null));
    // A repository that stayed on the archived team can be re-saved as it is.
    assertThat(new RepositoryService(fx.structure).mapToTeam("checkout-api", "t:checkout").teamId())
        .isEqualTo("t:checkout");
  }

  @Test
  void archivingIsRefusedTwiceForAFutureDateAndForABadDestination() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> service.archiveTeam(ADMIN, "t:checkout", TODAY.plusDays(1), null));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () ->
                service.archiveTeam(
                    ADMIN, "t:checkout", NOV30, new ArchivePlan("t:checkout", null)));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> service.archiveTeam(ADMIN, "t:checkout", NOV30, new ArchivePlan("t:x", null)));
    // A date before a member joined refuses the whole archive: nobody is half-moved.
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () -> service.archiveTeam(ADMIN, "t:checkout", LocalDate.of(2025, 12, 31), null));
    assertThat(fx.team("t:checkout").isArchived()).isFalse();
    assertThat(fx.person("p:ana").currentTeamId()).contains("t:checkout");

    service.archiveTeam(ADMIN, "t:checkout", NOV30, null);
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.archiveTeam(ADMIN, "t:checkout", NOV30, null));
  }

  @Test
  void undoingAnArchiveBringsBackTheTeamItsMembersAndItsRepositories() {
    AuditEntry entry =
        service.archiveTeam(ADMIN, "t:checkout", NOV30, new ArchivePlan("t:antifraude", "t:sre"));

    fx.audit.undo(ADMIN, entry.id());

    assertThat(fx.team("t:checkout").isArchived()).isFalse();
    assertThat(fx.person("p:bruno").currentTeamId()).contains("t:checkout");
    assertThat(fx.person("p:bruno").memberships()).hasSize(1);
    assertThat(fx.structure.findRepository("checkout-api").orElseThrow().teamId())
        .isEqualTo("t:checkout");
  }

  @Test
  void aVerticalIsArchivedOnlyWhenItHasNoActiveTeams() {
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.archiveVertical(ADMIN, "v:plat", NOV30));

    service.archiveTeam(ADMIN, "t:sre", NOV30, null);
    AuditEntry entry = service.archiveVertical(ADMIN, "v:plat", NOV30);

    assertThat(fx.structure.findVertical("v:plat").orElseThrow().archivedOn()).isEqualTo(NOV30);
    assertThat(entry.detail()).isEqualTo("Arquivada a partir de 30/11/2026");
    assertThat(new StructureService(fx.structure).tree().children())
        .extracting(TreeNode::id)
        .containsExactly("v:pag");
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.archiveVertical(ADMIN, "v:plat", NOV30));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> new StructureService(fx.structure).createTeam("Novo", "v:plat", null));
  }

  @Test
  void restoringGoesTopDownAndOnlyForArchivedNodes() {
    service.archiveTeam(ADMIN, "t:sre", NOV30, null);
    service.archiveVertical(ADMIN, "v:plat", NOV30);

    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.restoreTeam(ADMIN, "t:sre"));
    AuditEntry vertical = service.restoreVertical(ADMIN, "v:plat");
    AuditEntry team = service.restoreTeam(ADMIN, "t:sre");

    assertThat(fx.team("t:sre").isArchived()).isFalse();
    assertThat(vertical.detail()).isEqualTo("Estava arquivada desde 30/11/2026");
    assertThat(team.detail()).isEqualTo("Estava arquivado desde 30/11/2026");
    // People do not come back on their own: restoring only reopens the node.
    assertThat(fx.person("p:novo").currentTeamId()).isEmpty();
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.restoreTeam(ADMIN, "t:sre"));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.restoreVertical(ADMIN, "v:plat"));
  }
}
