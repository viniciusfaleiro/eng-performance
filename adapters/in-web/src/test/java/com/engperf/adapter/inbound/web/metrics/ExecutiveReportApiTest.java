package com.engperf.adapter.inbound.web.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.engperf.adapter.inbound.web.auth.AuthWeb;
import com.engperf.adapter.inbound.web.auth.AuthWebExceptionHandler;
import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.metrics.ExecutiveReport;
import com.engperf.application.metrics.MetricCatalog;
import com.engperf.application.metrics.PeriodResolver;
import com.engperf.application.metrics.ReportGrading;
import com.engperf.application.metrics.ReportMetric;
import com.engperf.application.metrics.ReportPage;
import com.engperf.application.port.inbound.ExecutiveReportUseCase;
import com.engperf.application.port.inbound.PeriodResolverUseCase;
import com.engperf.domain.access.AccessScope;
import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.account.Role;
import com.engperf.domain.account.UserAccount;
import com.engperf.domain.metrics.ContainerFilter;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricValue;
import com.engperf.domain.metrics.Period;
import com.engperf.domain.metrics.Tier;
import com.engperf.domain.metrics.TierBands;
import com.engperf.domain.metrics.WorkType;
import com.engperf.domain.metrics.WorkTypeFilter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Executive report API: tiers, bands and page badges for an in-scope node; 403 outside the scope;
 * the selection (period, work type, container) reaches the use case as on the dashboards.
 */
class ExecutiveReportApiTest {

  private static final PeriodResolverUseCase PERIODS =
      new PeriodResolver(Clock.fixed(Instant.parse("2026-06-30T12:00:00Z"), ZoneOffset.UTC));

  private final FakeReports reports = new FakeReports();
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc =
        MockMvcBuilders.standaloneSetup(new ExecutiveReportController(reports, PERIODS))
            .setControllerAdvice(new AuthWebExceptionHandler())
            .build();
  }

  private static AuthenticatedUser user(AccessScope scope) {
    return new AuthenticatedUser(
        new UserAccount("u:x", "X", "x@x.com", Role.MANAGER, AccountStatus.ACTIVE, "p:ana", "h"),
        scope);
  }

  private static AccessScope admin() {
    return new AccessScope(true, true, Set.of(), Set.of(), Set.of());
  }

  private static AccessScope managerOf(String team) {
    return new AccessScope(false, false, Set.of(), Set.of(team), Set.of());
  }

  @Test
  void returnsTiersBandsAndBadgesPerPage() throws Exception {
    mvc.perform(
            get("/api/reports/executive?node=t:checkout&freq=Mensal")
                .requestAttr(AuthWeb.USER, user(admin())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nodeId").value("t:checkout"))
        .andExpect(jsonPath("$.minSample").value(5))
        .andExpect(jsonPath("$.referencePeriods").value(6))
        .andExpect(jsonPath("$.periodDays").value(30))
        .andExpect(jsonPath("$.elapsedDays").value(10))
        .andExpect(jsonPath("$.inProgress").value(true))
        .andExpect(jsonPath("$.pages[0].key").value("fluxo"))
        .andExpect(jsonPath("$.pages[0].badge").value("alto"))
        .andExpect(jsonPath("$.pages[0].badgeStatus").value("graded"))
        .andExpect(jsonPath("$.pages[0].metrics[0].key").value("cycle_time"))
        .andExpect(jsonPath("$.pages[0].metrics[0].tier").value("alto"))
        .andExpect(jsonPath("$.pages[0].metrics[0].grading").value("graded"))
        .andExpect(jsonPath("$.pages[0].metrics[0].basis").value("fixed"))
        .andExpect(jsonPath("$.pages[0].metrics[0].sample").value(12))
        .andExpect(jsonPath("$.pages[0].metrics[0].bands.elite").value(72.0))
        .andExpect(jsonPath("$.pages[0].metrics[0].changePct").value(-20.0))
        .andExpect(jsonPath("$.pages[0].metrics[1].basis").value("own_median"))
        .andExpect(jsonPath("$.pages[0].metrics[1].reference").value(10.0));
  }

  @Test
  void aPageWithoutEnoughGradedMetricsSaysSoInsteadOfABadge() throws Exception {
    mvc.perform(
            get("/api/reports/executive?node=t:checkout&freq=Diário")
                .requestAttr(AuthWeb.USER, user(admin())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pages[1].key").value("ia"))
        .andExpect(jsonPath("$.pages[1].badgeLabel").value("Maturidade de adoção de IA"))
        .andExpect(jsonPath("$.pages[1].badge").doesNotExist())
        .andExpect(jsonPath("$.pages[1].badgeStatus").value("insufficient"))
        .andExpect(jsonPath("$.pages[1].metrics[0].tier").doesNotExist())
        .andExpect(jsonPath("$.pages[1].metrics[0].grading").value("small_sample"))
        .andExpect(jsonPath("$.pages[1].metrics[0].bands").doesNotExist());
  }

  @Test
  void theSelectionReachesTheUseCase() throws Exception {
    mvc.perform(
            get("/api/reports/executive?node=t:checkout&freq=Mensal&period=2026-05-10"
                    + "&workType=bug&container=leaves")
                .requestAttr(AuthWeb.USER, user(admin())))
        .andExpect(status().isOk());

    assertThat(reports.period.start()).hasToString("2026-05-01");
    assertThat(reports.workTypes).isEqualTo(WorkTypeFilter.of(WorkType.BUG));
    assertThat(reports.containers).isEqualTo(ContainerFilter.byKey("leaves").orElseThrow());
  }

  @Test
  void aManagerGetsTheOwnTeamAndIsRefusedAnother() throws Exception {
    AuthenticatedUser manager = user(managerOf("t:checkout"));
    mvc.perform(get("/api/reports/executive?node=t:checkout").requestAttr(AuthWeb.USER, manager))
        .andExpect(status().isOk());
    mvc.perform(get("/api/reports/executive?node=t:sre").requestAttr(AuthWeb.USER, manager))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/reports/executive?node=all").requestAttr(AuthWeb.USER, manager))
        .andExpect(status().isForbidden());
  }

  @Test
  void thereIsNoReportOfAPerson() throws Exception {
    mvc.perform(get("/api/reports/executive?node=p:ana").requestAttr(AuthWeb.USER, user(admin())))
        .andExpect(status().isBadRequest());
  }

  /** Two pages are enough to see every shape the payload takes. */
  private static final class FakeReports implements ExecutiveReportUseCase {
    Period period;
    WorkTypeFilter workTypes;
    ContainerFilter containers;

    @Override
    public ExecutiveReport report(
        String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
      this.period = period;
      this.workTypes = workTypes;
      this.containers = containers;
      MetricCatalog catalog = new MetricCatalog();
      MetricDefinition cycle = catalog.find("cycle_time").orElseThrow();
      MetricDefinition throughput = catalog.find("throughput").orElseThrow();
      MetricDefinition share = catalog.find("ai_share").orElseThrow();
      ReportPage fluxo =
          new ReportPage(
              "fluxo",
              "Classificação de Fluxo",
              Tier.ALTO,
              List.of(
                  new ReportMetric(
                      cycle,
                      MetricValue.of(96.0, 120.0, cycle.direction()),
                      Tier.ALTO,
                      ReportGrading.GRADED,
                      12,
                      cycle.tierBands().orElseThrow(),
                      null),
                  new ReportMetric(
                      throughput,
                      MetricValue.of(12.0, 10.0, throughput.direction()),
                      Tier.ELITE,
                      ReportGrading.GRADED,
                      12,
                      new TierBands(11.0, 9.5, 8.0),
                      10.0)));
      ReportPage ia =
          new ReportPage(
              "ia",
              "Maturidade de adoção de IA",
              null,
              List.of(
                  new ReportMetric(
                      share,
                      MetricValue.of(0.5, null, share.direction()),
                      null,
                      ReportGrading.SMALL_SAMPLE,
                      2,
                      null,
                      null)));
      return new ExecutiveReport(nodeId, 5, 6, 30, 10, true, List.of(fluxo, ia));
    }
  }
}
