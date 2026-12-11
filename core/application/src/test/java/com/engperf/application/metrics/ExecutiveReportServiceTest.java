package com.engperf.application.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.engperf.application.port.inbound.AiDashboardUseCase;
import com.engperf.application.port.inbound.MetricsQueryUseCase;
import com.engperf.domain.metrics.ContainerFilter;
import com.engperf.domain.metrics.Coverage;
import com.engperf.domain.metrics.Frequency;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricExplanation;
import com.engperf.domain.metrics.MetricValue;
import com.engperf.domain.metrics.Period;
import com.engperf.domain.metrics.Tier;
import com.engperf.domain.metrics.WorkType;
import com.engperf.domain.metrics.WorkTypeFilter;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The report over a stubbed engine: which number feeds which rule, and which sample decides whether
 * a metric is graded.
 */
class ExecutiveReportServiceTest {

  private static final MetricCatalog CATALOG = new MetricCatalog();
  private static final Period JUNE = Period.of(Frequency.MONTHLY, LocalDate.of(2026, 6, 10));

  private final StubMetrics metrics = new StubMetrics();
  private final StubAi ai = new StubAi();
  // Julho: junho já terminou, então a leitura padrão dos testes é de um período completo.
  private static final Clock AFTER_JUNE =
      Clock.fixed(Instant.parse("2026-07-15T12:00:00Z"), ZoneOffset.UTC);

  private final ExecutiveReportService service =
      new ExecutiveReportService(metrics, CATALOG, ai, AFTER_JUNE);

  @Test
  void gradesTheThreePagesFromTheDashboardNumbers() {
    healthyTeam();

    ExecutiveReport report = service.report("t:checkout", JUNE);

    assertThat(report.nodeId()).isEqualTo("t:checkout");
    assertThat(report.minSample()).isEqualTo(5);
    assertThat(report.referencePeriods()).isEqualTo(6);
    assertThat(report.pages()).extracting(ReportPage::key).containsExactly("fluxo", "dora", "ia");

    ReportPage fluxo = report.pages().get(0);
    assertThat(fluxo.metrics())
        .extracting(m -> m.definition().key())
        .containsExactly("cycle_time", "throughput", "flow_efficiency", "flow_lead_time");
    // Cycle 60 h Elite · Throughput 44 sobre mediana 40 = 110% Elite · FE 30% Alto · Lead 400 h
    // Alto → (4+4+3+3)/4 = 3,5 → Alto.
    assertThat(fluxo.metrics())
        .extracting(ReportMetric::tier)
        .containsExactly(Tier.ELITE, Tier.ELITE, Tier.ALTO, Tier.ALTO);
    assertThat(fluxo.metrics().get(1).reference()).isEqualTo(40.0);
    assertThat(fluxo.metrics().get(0).sample()).isEqualTo(44);
    assertThat(fluxo.badge()).isEqualTo(Tier.ALTO);
    assertThat(fluxo.badgeLabel()).isEqualTo("Classificação de Fluxo");

    ReportPage dora = report.pages().get(1);
    // 30 deploys em 30 dias Elite · lead 100 h Alto · CFR 20% Alto · MTTR 30 h Médio →
    // (4+3+3+2)/4 = 3 → Alto.
    assertThat(dora.metrics())
        .extracting(ReportMetric::tier)
        .containsExactly(Tier.ELITE, Tier.ALTO, Tier.ALTO, Tier.MEDIO);
    assertThat(dora.metrics().get(0).bands().elite()).isEqualTo(30.0);
    assertThat(dora.badge()).isEqualTo(Tier.ALTO);

    ReportPage ia = report.pages().get(2);
    assertThat(ia.badgeLabel()).isEqualTo("Maturidade de adoção de IA");
    assertThat(ia.metrics())
        .extracting(m -> m.definition().key())
        .containsExactly("ai_share", "ai_adoption", "ai_impact");
    // 55% Elite · 70% Alto · 12% mais rápido Alto → (4+3+3)/3 = 3,33 → Alto.
    assertThat(ia.metrics())
        .extracting(ReportMetric::tier)
        .containsExactly(Tier.ELITE, Tier.ALTO, Tier.ALTO);
    assertThat(ia.metrics().get(0).sample()).isEqualTo(200);
    assertThat(ia.badge()).isEqualTo(Tier.ALTO);
  }

  @Test
  void aMonthInProgressComparesThroughputWithTheElapsedSliceOfItsHistory() {
    healthyTeam();
    metrics.put("throughput", 15);
    Clock tenthOfJune = Clock.fixed(Instant.parse("2026-06-10T12:00:00Z"), ZoneOffset.UTC);

    ExecutiveReport report =
        new ExecutiveReportService(metrics, CATALOG, ai, tenthOfJune).report("t:checkout", JUNE);

    assertThat(report.periodDays()).isEqualTo(30);
    assertThat(report.elapsedDays()).isEqualTo(10);
    assertThat(report.inProgress()).isTrue();
    // Mediana 40 → 13,3 para 10 de 30 dias; 15 itens são 112% disso: Elite, não Baixo.
    ReportMetric throughput = report.pages().get(0).metrics().get(1);
    assertThat(throughput.reference())
        .isCloseTo(40.0 / 3, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(throughput.tier()).isEqualTo(Tier.ELITE);
  }

  @Test
  void todayIsInProgressEvenThoughItsOnlyDayHasElapsed() {
    healthyTeam();
    Clock tenthOfJune = Clock.fixed(Instant.parse("2026-06-10T12:00:00Z"), ZoneOffset.UTC);

    ExecutiveReport report =
        new ExecutiveReportService(metrics, CATALOG, ai, tenthOfJune)
            .report("t:checkout", Period.of(Frequency.DAILY, LocalDate.of(2026, 6, 10)));

    assertThat(report.periodDays()).isEqualTo(1);
    assertThat(report.elapsedDays()).isEqualTo(1);
    assertThat(report.inProgress()).isTrue();
  }

  @Test
  void aFinishedPeriodHasRunAllItsDays() {
    healthyTeam();

    ExecutiveReport report = service.report("t:checkout", JUNE);

    assertThat(report.elapsedDays()).isEqualTo(report.periodDays()).isEqualTo(30);
    assertThat(report.inProgress()).isFalse();
  }

  @Test
  void aQuietDayLeavesEveryPageWithoutABadge() {
    healthyTeam();
    metrics.put("throughput", 2);
    metrics.put("deploy_freq", 1);
    metrics.put("commit_count", 3);
    metrics.previousThroughput = List.of(1.0, 2.0, 1.0, 0.0, 2.0, 1.0);
    ai.cohorts = new Coverage(1, 2);

    ExecutiveReport report = service.report("t:checkout", Period.of(Frequency.DAILY, JUNE.start()));

    ReportPage fluxo = report.pages().get(0);
    assertThat(fluxo.metrics())
        .extracting(ReportMetric::grading)
        .containsOnly(ReportGrading.SMALL_SAMPLE);
    assertThat(fluxo.badge()).isNull();

    // Deploy Frequency é contagem e continua classificada; sozinha não faz um selo.
    ReportPage dora = report.pages().get(1);
    assertThat(dora.metrics().get(0).tier()).isEqualTo(Tier.ELITE);
    assertThat(dora.metrics().subList(1, 4))
        .extracting(ReportMetric::grading)
        .containsOnly(ReportGrading.SMALL_SAMPLE);
    assertThat(dora.badge()).isNull();

    assertThat(report.pages().get(2).badge()).isNull();
  }

  @Test
  void oneWorstMetricCapsThePageOneTierAboveIt() {
    healthyTeam();
    metrics.put("cycle_time", 10);
    metrics.put("flow_efficiency", 0.9);
    metrics.put("flow_lead_time", 5000); // Baixo

    ReportPage fluxo = service.report("t:checkout", JUNE).pages().get(0);

    // Elite, Elite, Elite, Baixo: média 3,25 seria Alto; o teto é Médio.
    assertThat(fluxo.badge()).isEqualTo(Tier.MEDIO);
  }

  @Test
  void aiImpactWithOnlyOneCohortIsNotGraded() {
    healthyTeam();
    ai.cohorts = new Coverage(40, 40);

    ReportPage ia = service.report("t:checkout", JUNE).pages().get(2);

    assertThat(ia.metrics().get(2).grading()).isEqualTo(ReportGrading.NO_COMPARISON);
    // As duas restantes ainda fazem o selo: (4+3)/2 = 3,5 → Alto.
    assertThat(ia.badge()).isEqualTo(Tier.ALTO);
  }

  @Test
  void fluxoAndIaHonourTheSelectionWhileDoraReadsEverything() {
    healthyTeam();
    WorkTypeFilter bugs = WorkTypeFilter.of(WorkType.BUG);

    service.report("t:checkout", JUNE, bugs, ContainerFilter.none());

    assertThat(metrics.cardFilters).containsExactly(bugs, WorkTypeFilter.none());
    assertThat(metrics.seriesFilter).isEqualTo(bugs);
    assertThat(ai.filter).isEqualTo(bugs);
  }

  @Test
  void withoutASelectionTheEngineIsReadOnce() {
    healthyTeam();

    service.report("t:checkout", JUNE);

    assertThat(metrics.cardFilters).containsExactly(WorkTypeFilter.none());
  }

  @Test
  void metricsTheEngineDidNotReturnAreLeftOut() {
    ai.cohorts = new Coverage(0, 0);

    ExecutiveReport report = service.report("t:checkout", JUNE);

    assertThat(report.pages().get(0).metrics()).isEmpty();
    assertThat(report.pages().get(1).metrics()).isEmpty();
    assertThat(report.pages().get(2).metrics()).hasSize(1);
    assertThat(report.pages()).extracting(ReportPage::badge).containsOnlyNulls();
  }

  private void healthyTeam() {
    metrics.put("cycle_time", 60);
    metrics.put("throughput", 44);
    metrics.put("flow_efficiency", 0.30);
    metrics.put("flow_lead_time", 400);
    metrics.put("deploy_freq", 30);
    metrics.put("lead_time", 100);
    metrics.put("cfr", 0.20);
    metrics.put("mttr", 30);
    metrics.put("ai_share", 0.55);
    metrics.put("ai_adoption", 0.70);
    metrics.put("commit_count", 200);
    metrics.previousThroughput = List.of(90.0, 38.0, 40.0, 42.0, 40.0, 36.0, 44.0);
    ai.impactPct = 12;
    ai.cohorts = new Coverage(25, 60);
  }

  private static final class StubMetrics implements MetricsQueryUseCase {
    private final Map<String, Double> values = new HashMap<>();
    final List<WorkTypeFilter> cardFilters = new ArrayList<>();
    List<Double> previousThroughput = List.of();
    WorkTypeFilter seriesFilter;

    void put(String key, double value) {
      values.put(key, value);
    }

    @Override
    public List<MetricCard> cards(
        String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
      cardFilters.add(workTypes);
      List<MetricCard> out = new ArrayList<>();
      for (MetricDefinition def : CATALOG.all()) {
        Double v = values.get(def.key());
        if (v != null) {
          out.add(
              new MetricCard(def, MetricValue.of(v, null, def.direction()), new Coverage(1, 1)));
        }
      }
      return out;
    }

    @Override
    public MetricSeries series(
        String metricKey,
        String nodeId,
        Period period,
        WorkTypeFilter workTypes,
        ContainerFilter containers) {
      seriesFilter = workTypes;
      MetricDefinition def = CATALOG.find(metricKey).orElseThrow();
      List<SeriesPoint> points = new ArrayList<>();
      for (Double v : previousThroughput) {
        points.add(new SeriesPoint("2026-01-01", MetricValue.of(v, null, def.direction())));
      }
      points.add(
          new SeriesPoint(
              "2026-06-01", MetricValue.of(values.get(metricKey), null, def.direction())));
      return new MetricSeries(def, points, new Coverage(1, 1));
    }

    @Override
    public List<MetricDefinition> catalog() {
      return CATALOG.all();
    }

    @Override
    public Map<String, MetricExplanation> viewExplanations() {
      return Map.of();
    }

    @Override
    public String attributionNote() {
      return "";
    }

    @Override
    public MetricSeries cohortSeries(
        String metricKey,
        String nodeId,
        Period period,
        boolean aiAssisted,
        WorkTypeFilter workTypes) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<MetricDrilldownItem> items(
        String metricKey,
        String nodeId,
        Period period,
        WorkTypeFilter workTypes,
        ContainerFilter containers) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<EntityShare> entityShares(
        String metricKey,
        String nodeId,
        Period period,
        WorkTypeFilter workTypes,
        ContainerFilter containers) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Map<String, Double> phaseHours(
        String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
      throw new UnsupportedOperationException();
    }

    @Override
    public ImpedimentReasons impediments(
        String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
      throw new UnsupportedOperationException();
    }
  }

  private static final class StubAi implements AiDashboardUseCase {
    double impactPct;
    Coverage cohorts = new Coverage(0, 0);
    WorkTypeFilter filter;

    @Override
    public AiDashboard dashboard(
        String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
      throw new UnsupportedOperationException();
    }

    @Override
    public AiCard impact(
        String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
      filter = workTypes;
      return new AiCard(
          MetricCatalog.AI_IMPACT,
          MetricValue.of(impactPct, null, MetricCatalog.AI_IMPACT.direction()),
          cohorts);
    }
  }
}
