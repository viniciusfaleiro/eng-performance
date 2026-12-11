package com.engperf.application.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.engperf.domain.metrics.Coverage;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricValue;
import com.engperf.domain.metrics.Tier;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The executive report's grading rules, on plain values. */
class ReportGraderTest {

  private static final MetricCatalog CATALOG = new MetricCatalog();

  private static MetricDefinition def(String key) {
    return CATALOG.find(key).orElseThrow();
  }

  private static MetricValue value(String key, double v) {
    return MetricValue.of(v, null, def(key).direction());
  }

  private static Tier fixedTier(String key, double v) {
    return ReportGrader.fixed(def(key), value(key, v), 30, 30).tier();
  }

  @Test
  void cycleTimeIsGradedInHours() {
    assertThat(fixedTier("cycle_time", 72)).isEqualTo(Tier.ELITE);
    assertThat(fixedTier("cycle_time", 72.5)).isEqualTo(Tier.ALTO);
    assertThat(fixedTier("cycle_time", 168)).isEqualTo(Tier.ALTO);
    assertThat(fixedTier("cycle_time", 336)).isEqualTo(Tier.MEDIO);
    assertThat(fixedTier("cycle_time", 337)).isEqualTo(Tier.BAIXO);
  }

  @Test
  void flowLeadTimeCutsAreSevenTwentyOneAndFortyFiveDays() {
    assertThat(fixedTier("flow_lead_time", 7 * 24)).isEqualTo(Tier.ELITE);
    assertThat(fixedTier("flow_lead_time", 21 * 24)).isEqualTo(Tier.ALTO);
    assertThat(fixedTier("flow_lead_time", 45 * 24)).isEqualTo(Tier.MEDIO);
    assertThat(fixedTier("flow_lead_time", 45 * 24 + 1)).isEqualTo(Tier.BAIXO);
  }

  @Test
  void flowEfficiencyIsHigherBetter() {
    assertThat(fixedTier("flow_efficiency", 0.40)).isEqualTo(Tier.ELITE);
    assertThat(fixedTier("flow_efficiency", 0.25)).isEqualTo(Tier.ALTO);
    assertThat(fixedTier("flow_efficiency", 0.15)).isEqualTo(Tier.MEDIO);
    assertThat(fixedTier("flow_efficiency", 0.149)).isEqualTo(Tier.BAIXO);
  }

  @Test
  void aiAdoptionAndShareHaveTheirOwnCuts() {
    assertThat(fixedTier("ai_adoption", 0.80)).isEqualTo(Tier.ELITE);
    assertThat(fixedTier("ai_adoption", 0.60)).isEqualTo(Tier.ALTO);
    assertThat(fixedTier("ai_adoption", 0.30)).isEqualTo(Tier.MEDIO);
    assertThat(fixedTier("ai_adoption", 0.29)).isEqualTo(Tier.BAIXO);
    assertThat(fixedTier("ai_share", 0.50)).isEqualTo(Tier.ELITE);
    assertThat(fixedTier("ai_share", 0.30)).isEqualTo(Tier.ALTO);
    assertThat(fixedTier("ai_share", 0.10)).isEqualTo(Tier.MEDIO);
    assertThat(fixedTier("ai_share", 0.09)).isEqualTo(Tier.BAIXO);
  }

  @Test
  void onlyMetricsWithADeclaredBandAreGraded() {
    assertThat(def("wip").tierBands()).isEmpty();
    assertThat(def("pr_size").tierBands()).isEmpty();
    assertThat(def("throughput").tierBands()).isEmpty();
    // As faixas DORA do catálogo seguem como foram declaradas.
    assertThat(def("lead_time").tierBands().orElseThrow().elite()).isEqualTo(24);
    assertThat(ReportBands.grade(def("wip"))).isSameAs(def("wip"));
  }

  @Test
  void fewerThanFiveItemsLeaveTheMetricWithoutATierButKeepTheBands() {
    ReportMetric small = ReportGrader.fixed(def("cycle_time"), value("cycle_time", 10), 4, 30);

    assertThat(small.tier()).isNull();
    assertThat(small.grading()).isEqualTo(ReportGrading.SMALL_SAMPLE);
    assertThat(small.sample()).isEqualTo(4);
    assertThat(small.bands().elite()).isEqualTo(72);

    ReportMetric enough = ReportGrader.fixed(def("cycle_time"), value("cycle_time", 10), 5, 30);
    assertThat(enough.tier()).isEqualTo(Tier.ELITE);
    assertThat(enough.grading()).isEqualTo(ReportGrading.GRADED);
  }

  @Test
  void aCountIsItsOwnSampleAndItsBandsAreScaledToThePeriod() {
    // 3 deploys em 30 dias = 0,1/dia: acima de 1/30 (Médio), abaixo de 1/7 (Alto).
    ReportMetric m = ReportGrader.count(def("deploy_freq"), value("deploy_freq", 3), 30);

    assertThat(m.tier()).isEqualTo(Tier.MEDIO);
    assertThat(m.grading()).isEqualTo(ReportGrading.GRADED);
    assertThat(m.sample()).isEqualTo(3);
    assertThat(m.bands().elite()).isEqualTo(30.0);
    assertThat(m.bands().medio()).isEqualTo(1.0);
  }

  @Test
  void throughputIsGradedAgainstTheMedianOfTheLastSixPeriods() {
    // Os seis últimos são 10..10 (mediana 10); os 100 mais antigos ficam fora da referência.
    List<Double> previous = List.of(100.0, 100.0, 10.0, 8.0, 12.0, 10.0, 10.0, 10.0);

    assertThat(relative(11, previous).tier()).isEqualTo(Tier.ELITE);
    assertThat(relative(10.9, previous).tier()).isEqualTo(Tier.ALTO);
    assertThat(relative(9.5, previous).tier()).isEqualTo(Tier.ALTO);
    assertThat(relative(8, previous).tier()).isEqualTo(Tier.MEDIO);
    assertThat(relative(7.9, previous).tier()).isEqualTo(Tier.BAIXO);

    ReportMetric m = relative(11, previous);
    assertThat(m.reference()).isEqualTo(10.0);
    assertThat(m.bands().elite()).isEqualTo(11.0);
    assertThat(m.bands().alto()).isEqualTo(9.5);
    assertThat(m.bands().medio()).isEqualTo(8.0);
  }

  @Test
  void anEvenNumberOfPeriodsTakesTheMiddleOfTheTwoCentralValues() {
    assertThat(relative(10, List.of(6.0, 8.0, 10.0, 20.0)).reference()).isEqualTo(9.0);
    assertThat(relative(10, List.of(6.0, 8.0, 20.0)).reference()).isEqualTo(8.0);
  }

  @Test
  void aPeriodInProgressIsHeldAgainstTheSameSliceOfTheReference() {
    // 10 dias de um mês de 30: a mediana de 60 itens vira 20 para a fatia decorrida.
    ReportMetric m =
        ReportGrader.relative(
            def("throughput"),
            value("throughput", 22),
            List.of(60.0, 60.0, 60.0, 60.0, 60.0, 60.0),
            ReportBands.THROUGHPUT_VS_OWN_MEDIAN,
            ReportBands.THROUGHPUT_REFERENCE_PERIODS,
            10.0 / 30.0);

    assertThat(m.reference()).isCloseTo(20.0, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(m.tier()).isEqualTo(Tier.ELITE);
  }

  @Test
  void aSmallOrMissingReferenceLeavesThroughputWithoutATier() {
    ReportMetric small = relative(3, List.of(1.0, 2.0, 0.0, 1.0, 3.0, 2.0));
    assertThat(small.tier()).isNull();
    assertThat(small.grading()).isEqualTo(ReportGrading.SMALL_SAMPLE);
    assertThat(small.bands()).isNull();

    ReportMetric none = relative(30, List.of());
    assertThat(none.tier()).isNull();
    assertThat(none.reference()).isEqualTo(0.0);
  }

  @Test
  void aiImpactNeedsBothCohortsAndEnoughPullRequests() {
    MetricDefinition def = ReportBands.grade(MetricCatalog.AI_IMPACT);

    assertThat(impact(24, new Coverage(6, 10)).tier()).isEqualTo(Tier.ELITE);
    assertThat(impact(10, new Coverage(6, 10)).tier()).isEqualTo(Tier.ALTO);
    assertThat(impact(0, new Coverage(6, 10)).tier()).isEqualTo(Tier.MEDIO);
    assertThat(impact(-5, new Coverage(6, 10)).tier()).isEqualTo(Tier.BAIXO);

    ReportMetric oneSided = impact(0, new Coverage(10, 10));
    assertThat(oneSided.grading()).isEqualTo(ReportGrading.NO_COMPARISON);
    assertThat(oneSided.tier()).isNull();
    assertThat(impact(0, new Coverage(0, 10)).grading()).isEqualTo(ReportGrading.NO_COMPARISON);

    ReportMetric small = impact(30, new Coverage(2, 4));
    assertThat(small.grading()).isEqualTo(ReportGrading.SMALL_SAMPLE);
    assertThat(small.bands()).isEqualTo(def.tierBands().orElseThrow());
  }

  @Test
  void thePageBadgeCountsOnlyGradedMetrics() {
    ReportMetric elite = ReportGrader.fixed(def("cycle_time"), value("cycle_time", 10), 30, 30);
    ReportMetric alto =
        ReportGrader.fixed(def("flow_lead_time"), value("flow_lead_time", 300), 30, 30);
    ReportMetric small =
        ReportGrader.fixed(def("flow_efficiency"), value("flow_efficiency", 0), 2, 30);

    // (4 + 3) / 2 = 3,5 → Alto; a métrica sem faixa não puxa a média para baixo.
    ReportPage page =
        ReportGrader.page("fluxo", "Classificação de Fluxo", List.of(elite, alto, small));
    assertThat(page.badge()).isEqualTo(Tier.ALTO);
    assertThat(page.metrics()).hasSize(3);

    ReportPage insufficient = ReportGrader.page("fluxo", "x", List.of(elite, small));
    assertThat(insufficient.badge()).isNull();
    assertThat(insufficient.badgeOptional()).isEmpty();
  }

  private static ReportMetric relative(double current, List<Double> previous) {
    return ReportGrader.relative(
        def("throughput"),
        value("throughput", current),
        previous,
        ReportBands.THROUGHPUT_VS_OWN_MEDIAN,
        ReportBands.THROUGHPUT_REFERENCE_PERIODS,
        1.0);
  }

  private static ReportMetric impact(double pct, Coverage cohorts) {
    MetricDefinition def = ReportBands.grade(MetricCatalog.AI_IMPACT);
    return ReportGrader.impact(def, MetricValue.of(pct, null, def.direction()), cohorts);
  }
}
