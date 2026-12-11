package com.engperf.application.metrics;

import java.util.List;

/**
 * The classification behind the executive report of a node in a period: one page per area (Fluxo,
 * DORA, IA), each with its graded metrics and its badge. Numbers are the node's aggregate — the
 * report never carries per-person data.
 *
 * @param minSample the sample below which a metric is left without a tier
 * @param referencePeriods how many previous periods make the throughput reference median
 * @param periodDays the days of the selected period — what a per-day benchmark divides by
 * @param elapsedDays the days of it already run; equal to {@code periodDays} unless it is a
 *     calendar bucket still in progress
 * @param inProgress whether the period is a calendar bucket still running — today included, so a
 *     daily reading of the current day is in progress even with its single day "elapsed"
 */
public record ExecutiveReport(
    String nodeId,
    int minSample,
    int referencePeriods,
    int periodDays,
    int elapsedDays,
    boolean inProgress,
    List<ReportPage> pages) {

  public ExecutiveReport {
    pages = List.copyOf(pages);
  }
}
