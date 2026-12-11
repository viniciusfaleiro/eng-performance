package com.engperf.application.metrics;

import com.engperf.application.port.inbound.AiDashboardUseCase;
import com.engperf.application.port.inbound.ExecutiveReportUseCase;
import com.engperf.application.port.inbound.MetricsQueryUseCase;
import com.engperf.domain.metrics.ContainerFilter;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.Period;
import com.engperf.domain.metrics.WorkTypeFilter;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Composes the classification behind the executive report: for each area (Fluxo, DORA, IA) the
 * node's metrics with their tiers, and the page badge derived from them. The values are the ones
 * the dashboards show — same engine, same selection — so the report can never disagree with the
 * screen it was exported from; what this adds is the grading ({@link ReportGrader}).
 *
 * <p>The sample behind each number comes from the count the same reading already has: completed
 * work items for the Fluxo medians and ratios, deploys for DORA, commits for the IA shares and PRs
 * for the AI impact.
 */
public final class ExecutiveReportService implements ExecutiveReportUseCase {

  static final String FLUXO_LABEL = "Classificação de Fluxo";
  static final String DORA_LABEL = "Classificação DORA";
  static final String IA_LABEL = "Maturidade de adoção de IA";

  private static final String THROUGHPUT = "throughput";
  private static final String DEPLOYS = "deploy_freq";
  private static final String COMMITS = "commit_count";

  private final MetricsQueryUseCase metrics;
  private final MetricCatalog catalog;
  private final AiDashboardUseCase ai;
  private final Clock clock;

  public ExecutiveReportService(
      MetricsQueryUseCase metrics, MetricCatalog catalog, AiDashboardUseCase ai, Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.metrics = Objects.requireNonNull(metrics, "metrics must not be null");
    this.catalog = Objects.requireNonNull(catalog, "catalog must not be null");
    this.ai = Objects.requireNonNull(ai, "ai must not be null");
  }

  @Override
  public ExecutiveReport report(
      String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
    int periodDays = (int) period.days();
    LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
    boolean inProgress = period.inProgress(today);
    int elapsedDays =
        inProgress ? period.frequency().elapsedDays(period.start(), today) : periodDays;
    double elapsedShare = periodDays > 0 ? (double) elapsedDays / periodDays : 1.0;
    Map<String, MetricCard> selected = byKey(metrics.cards(nodeId, period, workTypes, containers));
    // DORA não filtra por tipo de trabalho nem por itens, como no dashboard: sem seleção as duas
    // leituras são a mesma, e não há por que pedir a segunda.
    Map<String, MetricCard> unfiltered =
        workTypes.isEmpty() && containers.isEmpty()
            ? selected
            : byKey(metrics.cards(nodeId, period));
    return new ExecutiveReport(
        nodeId,
        ReportGrader.MIN_SAMPLE,
        ReportBands.THROUGHPUT_REFERENCE_PERIODS,
        periodDays,
        elapsedDays,
        inProgress,
        List.of(
            fluxo(nodeId, period, workTypes, containers, selected, periodDays, elapsedShare),
            dora(unfiltered, periodDays),
            ia(nodeId, period, workTypes, containers, selected, periodDays)));
  }

  private ReportPage fluxo(
      String nodeId,
      Period period,
      WorkTypeFilter workTypes,
      ContainerFilter containers,
      Map<String, MetricCard> cards,
      int periodDays,
      double elapsedShare) {
    long completed = count(cards, THROUGHPUT);
    List<ReportMetric> out = new ArrayList<>();
    for (String key : ReportBands.REPORT_FLUXO) {
      MetricCard card = cards.get(key);
      if (card == null) {
        continue;
      }
      if (key.equals(THROUGHPUT)) {
        out.add(
            ReportGrader.relative(
                card.definition(),
                card.current(),
                previous(metrics.series(key, nodeId, period, workTypes, containers)),
                ReportBands.THROUGHPUT_VS_OWN_MEDIAN,
                ReportBands.THROUGHPUT_REFERENCE_PERIODS,
                elapsedShare));
      } else {
        out.add(ReportGrader.fixed(card.definition(), card.current(), completed, periodDays));
      }
    }
    return ReportGrader.page("fluxo", FLUXO_LABEL, out);
  }

  private ReportPage dora(Map<String, MetricCard> cards, int periodDays) {
    long deploys = count(cards, DEPLOYS);
    List<ReportMetric> out = new ArrayList<>();
    for (MetricDefinition def : catalog.dora()) {
      MetricCard card = cards.get(def.key());
      if (card == null) {
        continue;
      }
      out.add(
          def.key().equals(DEPLOYS)
              ? ReportGrader.count(def, card.current(), periodDays)
              : ReportGrader.fixed(def, card.current(), deploys, periodDays));
    }
    return ReportGrader.page("dora", DORA_LABEL, out);
  }

  private ReportPage ia(
      String nodeId,
      Period period,
      WorkTypeFilter workTypes,
      ContainerFilter containers,
      Map<String, MetricCard> cards,
      int periodDays) {
    long commits = count(cards, COMMITS);
    List<ReportMetric> out = new ArrayList<>();
    for (MetricDefinition def : catalog.ia()) {
      MetricCard card = cards.get(def.key());
      if (card != null) {
        out.add(ReportGrader.fixed(def, card.current(), commits, periodDays));
      }
    }
    AiCard impact = ai.impact(nodeId, period, workTypes, containers);
    out.add(
        ReportGrader.impact(
            ReportBands.grade(impact.definition()), impact.value(), impact.coverage()));
    return ReportGrader.page("ia", IA_LABEL, out);
  }

  /** The points before the current one, oldest first. */
  private static List<Double> previous(MetricSeries series) {
    List<SeriesPoint> points = series.points();
    List<Double> out = new ArrayList<>();
    for (int i = 0; i < points.size() - 1; i++) {
      out.add(points.get(i).value().value());
    }
    return out;
  }

  private static long count(Map<String, MetricCard> cards, String key) {
    MetricCard card = cards.get(key);
    return card == null ? 0L : Math.round(card.current().value());
  }

  private static Map<String, MetricCard> byKey(List<MetricCard> cards) {
    Map<String, MetricCard> out = new LinkedHashMap<>();
    for (MetricCard card : cards) {
      out.put(card.definition().key(), card);
    }
    return out;
  }
}
