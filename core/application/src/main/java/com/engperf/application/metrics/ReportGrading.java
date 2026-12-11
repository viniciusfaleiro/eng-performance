package com.engperf.application.metrics;

/** Whether a report metric got a tier and, when it did not, why. */
public enum ReportGrading {
  /** The metric carries a tier. */
  GRADED,
  /** Too few items/PRs/deploys behind the number for a tier to mean anything. */
  SMALL_SAMPLE,
  /**
   * The comparison the metric is made of has only one side (PRs only with, or only without, AI).
   */
  NO_COMPARISON
}
