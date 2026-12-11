package com.engperf.application.metrics;

import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.TierBands;
import java.util.List;
import java.util.Map;

/**
 * The product's own tier bands for the Fluxo and IA metrics, applied to the catalog next to the
 * DORA benchmark bands. They are fixed cuts — never quartiles across teams, which would turn the
 * scale into a comparison between teams — and they are <em>not</em> an industry benchmark: the
 * executive report says so wherever it shows them.
 *
 * <p>Every band is in the unit of its metric: hours for the two medians, a 0..1 ratio for the
 * shares, percentage points for the AI impact.
 */
final class ReportBands {

  /**
   * The four Fluxo metrics the executive report grades, in page order. WIP, PR size and review time
   * stay out: they describe the work in hand, not the delivery the page classifies.
   */
  static final List<String> REPORT_FLUXO =
      List.of("cycle_time", "throughput", "flow_efficiency", "flow_lead_time");

  /**
   * Throughput has no absolute band — 40 items is a lot for one team and little for another — so it
   * is graded against the node's <em>own</em> recent history: the ratio between the period's count
   * and the median of the {@link #THROUGHPUT_REFERENCE_PERIODS} periods before it, at the same
   * frequency. ≥110% Elite, ≥95% Alto, ≥80% Médio, below that Baixo.
   */
  static final TierBands THROUGHPUT_VS_OWN_MEDIAN = new TierBands(1.10, 0.95, 0.80);

  /** How many previous periods make the reference median throughput is graded against. */
  static final int THROUGHPUT_REFERENCE_PERIODS = 6;

  private static final Map<String, TierBands> FIXED =
      Map.of(
          // Em horas, como o app mostra: até 72 h Elite, até 168 h Alto, até 336 h Médio.
          "cycle_time", new TierBands(72, 168, 336),
          // Até 7, 21 e 45 dias — em horas, a unidade da métrica.
          "flow_lead_time", new TierBands(168, 504, 1080),
          "flow_efficiency", new TierBands(0.40, 0.25, 0.15),
          // IA: maturidade de adoção, não desempenho.
          "ai_share", new TierBands(0.50, 0.30, 0.10),
          "ai_adoption", new TierBands(0.80, 0.60, 0.30),
          // PRs com IA ≥20% mais rápidos Elite, ≥10% Alto, ≥0% Médio; mais lentos, Baixo.
          "ai_impact", new TierBands(20, 10, 0));

  private ReportBands() {}

  /** The definition with its band, when the product declares one for it; unchanged otherwise. */
  static MetricDefinition grade(MetricDefinition def) {
    TierBands bands = FIXED.get(def.key());
    return bands == null ? def : def.graded(bands);
  }

  /** {@link #grade} over the whole catalog, leaving the DORA benchmark bands as declared. */
  static List<MetricDefinition> attach(List<MetricDefinition> definitions) {
    return definitions.stream().map(ReportBands::grade).toList();
  }
}
