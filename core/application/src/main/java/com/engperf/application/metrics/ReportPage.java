package com.engperf.application.metrics;

import com.engperf.domain.metrics.Tier;
import java.util.List;
import java.util.Optional;

/**
 * One page of the executive report: a group of graded metrics and the single badge derived from
 * them. {@code badge} is null when fewer than two metrics could be graded ("amostra insuficiente").
 *
 * @param key {@code fluxo}, {@code dora} or {@code ia}
 * @param badgeLabel what the badge classifies — the IA page reads as adoption maturity, not as
 *     performance
 */
public record ReportPage(String key, String badgeLabel, Tier badge, List<ReportMetric> metrics) {

  public ReportPage {
    metrics = List.copyOf(metrics);
  }

  public Optional<Tier> badgeOptional() {
    return Optional.ofNullable(badge);
  }
}
