package com.engperf.application.metrics;

import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricValue;
import com.engperf.domain.metrics.Tier;
import com.engperf.domain.metrics.TierBands;
import java.util.Optional;

/**
 * One metric of an executive-report page: the value, its tier (when it could be graded) and the
 * bands it was graded against, already in the unit of {@code value} — per-day benchmarks multiplied
 * by the period's days, relative bands multiplied by the reference — so a reader of the report can
 * draw "the next tier starts here" without knowing how each metric is normalized.
 *
 * @param tier the tier, or null when {@code grading} is not {@link ReportGrading#GRADED}
 * @param sample how many items/PRs/deploys/commits stand behind the value in the period
 * @param bands the cuts in the unit of {@code value}, or null when the metric has none
 * @param reference the node's own median the metric was graded against, or null for fixed bands
 */
public record ReportMetric(
    MetricDefinition definition,
    MetricValue value,
    Tier tier,
    ReportGrading grading,
    long sample,
    TierBands bands,
    Double reference) {

  public Optional<Tier> tierOptional() {
    return Optional.ofNullable(tier);
  }

  public Optional<TierBands> bandsOptional() {
    return Optional.ofNullable(bands);
  }
}
