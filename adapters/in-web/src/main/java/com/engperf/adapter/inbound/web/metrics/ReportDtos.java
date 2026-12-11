package com.engperf.adapter.inbound.web.metrics;

import com.engperf.application.metrics.ExecutiveReport;
import com.engperf.application.metrics.ReportMetric;
import com.engperf.application.metrics.ReportPage;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricValue;
import com.engperf.domain.metrics.TierBands;
import java.util.List;
import java.util.Locale;

/** Response payloads for the executive report's classification. */
public final class ReportDtos {

  private ReportDtos() {}

  /** The three cuts, in the unit of the metric's value. */
  public record BandsDto(double elite, double alto, double medio) {

    static BandsDto from(TierBands b) {
      return new BandsDto(b.elite(), b.alto(), b.medio());
    }
  }

  /**
   * @param tier {@code elite|alto|medio|baixo}, or null when the metric was not graded
   * @param grading {@code graded|small_sample|no_comparison}
   * @param basis {@code fixed} for catalog bands, {@code own_median} when graded against the node's
   *     own history
   * @param reference the node's own median behind an {@code own_median} grading, else null
   */
  public record ReportMetricDto(
      String key,
      String label,
      String unit,
      String direction,
      double value,
      Double changePct,
      String sentiment,
      String tier,
      String grading,
      long sample,
      String basis,
      Double reference,
      BandsDto bands) {

    static ReportMetricDto from(ReportMetric m) {
      MetricDefinition d = m.definition();
      MetricValue v = m.value();
      return new ReportMetricDto(
          d.key(),
          d.label(),
          d.unit(),
          lower(d.direction()),
          v.value(),
          v.changePct(),
          lower(v.sentiment()),
          m.tierOptional().map(ReportDtos::lower).orElse(null),
          lower(m.grading()),
          m.sample(),
          m.reference() == null ? "fixed" : "own_median",
          m.reference(),
          m.bandsOptional().map(BandsDto::from).orElse(null));
    }
  }

  /**
   * @param badge the page's tier, or null when fewer than two metrics could be graded
   * @param badgeStatus {@code graded} or {@code insufficient}
   */
  public record ReportPageDto(
      String key,
      String badgeLabel,
      String badge,
      String badgeStatus,
      List<ReportMetricDto> metrics) {

    static ReportPageDto from(ReportPage p) {
      return new ReportPageDto(
          p.key(),
          p.badgeLabel(),
          p.badgeOptional().map(ReportDtos::lower).orElse(null),
          p.badgeOptional().isPresent() ? "graded" : "insufficient",
          p.metrics().stream().map(ReportMetricDto::from).toList());
    }
  }

  /**
   * @param inProgress whether the period is a calendar bucket still running — its counts are
   *     partial, and the throughput reference is scaled to {@code elapsedDays}
   */
  public record ExecutiveReportDto(
      String nodeId,
      int minSample,
      int referencePeriods,
      int periodDays,
      int elapsedDays,
      boolean inProgress,
      List<ReportPageDto> pages) {

    public static ExecutiveReportDto from(ExecutiveReport r) {
      return new ExecutiveReportDto(
          r.nodeId(),
          r.minSample(),
          r.referencePeriods(),
          r.periodDays(),
          r.elapsedDays(),
          r.inProgress(),
          r.pages().stream().map(ReportPageDto::from).toList());
    }
  }

  private static String lower(Enum<?> e) {
    return e.name().toLowerCase(Locale.ROOT);
  }
}
