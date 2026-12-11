package com.engperf.application.metrics;

import com.engperf.domain.metrics.Aggregation;
import com.engperf.domain.metrics.Benchmark;
import com.engperf.domain.metrics.Coverage;
import com.engperf.domain.metrics.Direction;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricValue;
import com.engperf.domain.metrics.PageBadge;
import com.engperf.domain.metrics.Tier;
import com.engperf.domain.metrics.TierBands;
import java.util.ArrayList;
import java.util.List;

/**
 * The grading rules of the executive report, kept apart from where the numbers come from so each
 * rule can be read — and tested — on plain values.
 *
 * <ul>
 *   <li><b>Fixed bands</b>: the metric's {@link TierBands} from the catalog. A median or a ratio
 *       over fewer than {@link #MIN_SAMPLE} items/PRs/deploys gets no tier.
 *   <li><b>Counts</b> (Deployment Frequency): the count <em>is</em> the measurement, so there is no
 *       sample rule; the per-day benchmark is scaled to the period.
 *   <li><b>Own history</b> (Throughput): the period's count over the median of the previous
 *       periods; a reference below {@link #MIN_SAMPLE} is too small to compare against.
 *   <li><b>AI impact</b>: needs PRs on both sides of the comparison, and at least {@link
 *       #MIN_SAMPLE} of them.
 * </ul>
 */
final class ReportGrader {

  /** Below this many items/PRs/deploys a metric is shown without a tier ("amostra pequena"). */
  static final int MIN_SAMPLE = 5;

  private ReportGrader() {}

  /** A median or ratio graded against the catalog's fixed bands, subject to the sample rule. */
  static ReportMetric fixed(MetricDefinition def, MetricValue value, long sample, int periodDays) {
    TierBands bands = scaled(def, periodDays);
    if (sample < MIN_SAMPLE) {
      return new ReportMetric(def, value, null, ReportGrading.SMALL_SAMPLE, sample, bands, null);
    }
    Tier tier = Benchmark.classify(def, value.value(), periodDays).orElseThrow();
    return new ReportMetric(def, value, tier, ReportGrading.GRADED, sample, bands, null);
  }

  /** A count graded against a per-day benchmark: the count itself is the sample. */
  static ReportMetric count(MetricDefinition def, MetricValue value, int periodDays) {
    Tier tier = Benchmark.classify(def, value.value(), periodDays).orElseThrow();
    return new ReportMetric(
        def,
        value,
        tier,
        ReportGrading.GRADED,
        Math.round(value.value()),
        scaled(def, periodDays),
        null);
  }

  /**
   * A count graded against the node's own history: {@code previous} are the periods before the
   * current one, oldest first; only the last {@code referencePeriods} of them make the median.
   *
   * <p>{@code elapsedShare} is how much of the period has already run (1 for a finished one). A
   * period still in progress has a partial count, and holding it against the median of whole
   * periods would read "Baixo" every first week of the month; the reference is scaled to the same
   * slice instead — the rule the engine already applies to "vs. período anterior".
   */
  static ReportMetric relative(
      MetricDefinition def,
      MetricValue value,
      List<Double> previous,
      TierBands ratioBands,
      int referencePeriods,
      double elapsedShare) {
    long sample = Math.round(value.value());
    int from = Math.max(0, previous.size() - referencePeriods);
    double reference = median(previous.subList(from, previous.size())) * elapsedShare;
    if (reference < MIN_SAMPLE) {
      return new ReportMetric(
          def, value, null, ReportGrading.SMALL_SAMPLE, sample, null, reference);
    }
    Tier tier = Tier.of(value.value() / reference, ratioBands, Direction.HIGHER_BETTER);
    TierBands absolute =
        new TierBands(
            ratioBands.elite() * reference,
            ratioBands.alto() * reference,
            ratioBands.medio() * reference);
    return new ReportMetric(def, value, tier, ReportGrading.GRADED, sample, absolute, reference);
  }

  /**
   * The AI impact: {@code cohorts} carries the PRs with AI ({@code attributed}) over all PRs of the
   * comparison ({@code total}). With one side empty there is nothing to compare.
   */
  static ReportMetric impact(MetricDefinition def, MetricValue value, Coverage cohorts) {
    TierBands bands = def.tierBands().orElse(null);
    long sample = cohorts.total();
    if (cohorts.attributed() == 0 || cohorts.attributed() == cohorts.total()) {
      return new ReportMetric(def, value, null, ReportGrading.NO_COMPARISON, sample, bands, null);
    }
    return fixed(def, value, sample, 1);
  }

  /** The page with its badge: only graded metrics count, and fewer than two give no badge. */
  static ReportPage page(String key, String badgeLabel, List<ReportMetric> metrics) {
    List<Tier> graded = new ArrayList<>();
    for (ReportMetric m : metrics) {
      m.tierOptional().ifPresent(graded::add);
    }
    return new ReportPage(key, badgeLabel, PageBadge.of(graded).orElse(null), metrics);
  }

  /** The catalog bands in the unit of the value: a per-day benchmark times the period's days. */
  private static TierBands scaled(MetricDefinition def, int periodDays) {
    TierBands bands = def.tierBands().orElse(null);
    if (bands == null || def.aggregation() != Aggregation.SUM || periodDays <= 0) {
      return bands;
    }
    return new TierBands(
        bands.elite() * periodDays, bands.alto() * periodDays, bands.medio() * periodDays);
  }

  private static double median(List<Double> values) {
    if (values.isEmpty()) {
      return 0.0;
    }
    List<Double> sorted = new ArrayList<>(values);
    sorted.sort(Double::compare);
    int mid = sorted.size() / 2;
    return sorted.size() % 2 == 1 ? sorted.get(mid) : (sorted.get(mid - 1) + sorted.get(mid)) / 2.0;
  }
}
