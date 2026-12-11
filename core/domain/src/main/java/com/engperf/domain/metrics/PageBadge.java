package com.engperf.domain.metrics;

import java.util.Collection;
import java.util.Optional;

/**
 * The single classification a report page shows for a group of metrics, derived from the tiers of
 * the metrics that could be graded.
 *
 * <p>The rule: the average of the tiers (Elite 4 … Baixo 1) rounded <em>down</em>, and never more
 * than one tier above the worst metric — a page cannot read "Alto" while one of its metrics is
 * "Baixo". With fewer than {@link #MIN_GRADED} graded metrics there is no badge at all: one metric
 * does not describe a page.
 */
public final class PageBadge {

  /** How many graded metrics a page needs before it gets a badge. */
  public static final int MIN_GRADED = 2;

  private PageBadge() {}

  public static Optional<Tier> of(Collection<Tier> graded) {
    if (graded.size() < MIN_GRADED) {
      return Optional.empty();
    }
    int sum = 0;
    int worst = Integer.MAX_VALUE;
    for (Tier t : graded) {
      sum += t.score();
      worst = Math.min(worst, t.score());
    }
    int average = sum / graded.size(); // integer division = rounded down
    return Optional.of(Tier.ofScore(Math.min(average, worst + 1)));
  }
}
