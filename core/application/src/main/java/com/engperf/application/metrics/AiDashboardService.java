package com.engperf.application.metrics;

import com.engperf.application.port.inbound.AiDashboardUseCase;
import com.engperf.application.port.inbound.MetricsQueryUseCase;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.domain.metrics.ContainerFilter;
import com.engperf.domain.metrics.Coverage;
import com.engperf.domain.metrics.Direction;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricValue;
import com.engperf.domain.metrics.Period;
import com.engperf.domain.metrics.WorkTypeFilter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Composes the IA dashboard: the node's IA cards (AI share and adoption from the engine, AI impact
 * composed from the two cohort cycle-time series), the AI-adoption ranking of the node's children —
 * verticals at the overview, teams within a vertical, the team's own people within a team, and
 * nothing for a person — and the AI-vs-non-AI cycle-time series. Ranking people is scoped, not
 * public: only a caller allowed to view a person individually receives them, which keeps this the
 * manager's coaching over their own team.
 */
public final class AiDashboardService implements AiDashboardUseCase {

  private static final int TOP_N = 10;
  private static final String CYCLE_TIME = "code_cycle_time";

  private final MetricsQueryUseCase metrics;
  private final MetricCatalog catalog;
  private final StructureRepositoryPort structure;

  public AiDashboardService(
      MetricsQueryUseCase metrics, MetricCatalog catalog, StructureRepositoryPort structure) {
    this.metrics = Objects.requireNonNull(metrics, "metrics must not be null");
    this.catalog = Objects.requireNonNull(catalog, "catalog must not be null");
    this.structure = Objects.requireNonNull(structure, "structure must not be null");
  }

  @Override
  public AiDashboard dashboard(
      String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
    Map<String, MetricCard> nodeCards = cardsByKey(nodeId, period, workTypes, containers);

    List<AiCard> cards = new ArrayList<>();
    for (MetricDefinition def : catalog.ia()) {
      MetricCard c = nodeCards.get(def.key());
      if (c != null) {
        cards.add(AiCard.of(def, c));
      }
    }
    Impact impact = computeImpact(nodeId, period, workTypes, containers);
    cards.add(
        new AiCard(
            MetricCatalog.AI_IMPACT,
            impact.value(),
            impact.coverage(),
            !workTypes.isEmpty(),
            impact.untypedExcluded()));

    List<AdoptionRank> adoption = new ArrayList<>();
    for (Child ch : children(nodeId, period)) {
      Map<String, MetricCard> childCards = cardsByKey(ch.id(), period, workTypes, containers);
      adoption.add(new AdoptionRank(ch.id(), ch.label(), value(childCards, "ai_adoption")));
    }
    adoption.sort(Comparator.comparingDouble(AdoptionRank::adoption).reversed());
    if (adoption.size() > TOP_N) {
      adoption = new ArrayList<>(adoption.subList(0, TOP_N));
    }

    return new AiDashboard(
        nodeId, childType(nodeId), cards, adoption, impact.withAi(), impact.withoutAi());
  }

  @Override
  public AiCard impact(
      String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
    Impact i = computeImpact(nodeId, period, workTypes, containers);
    return new AiCard(
        MetricCatalog.AI_IMPACT,
        i.value(),
        i.coverage(),
        !workTypes.isEmpty(),
        i.untypedExcluded());
  }

  private Impact computeImpact(
      String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
    List<Double> withAi = seriesValues(nodeId, period, true, workTypes);
    List<Double> withoutAi = seriesValues(nodeId, period, false, workTypes);
    int last = withAi.size() - 1;
    double aiNow = withAi.get(last);
    double nonNow = withoutAi.get(last);
    double aiPrev = last > 0 ? withAi.get(last - 1) : 0.0;
    double nonPrev = last > 0 ? withoutAi.get(last - 1) : 0.0;

    MetricValue value;
    if (aiNow == 0.0 || nonNow == 0.0) {
      // Only one cohort present → no meaningful comparison; report zero impact, no evolution.
      value = MetricValue.of(0.0, null, Direction.HIGHER_BETTER);
    } else {
      Double prev = (aiPrev == 0.0 || nonPrev == 0.0) ? null : fasterPct(nonPrev, aiPrev);
      value = MetricValue.of(fasterPct(nonNow, aiNow), prev, Direction.HIGHER_BETTER);
    }
    // Coverage = share of the node's PRs that are AI-assisted (AI PRs over all PRs; the two
    // cohorts partition the population).
    MetricSeries aiPrs = metrics.cohortSeries("code_throughput", nodeId, period, true, workTypes);
    MetricSeries nonAiPrs =
        metrics.cohortSeries("code_throughput", nodeId, period, false, workTypes);
    long ai = Math.round(lastValue(aiPrs));
    long non = Math.round(lastValue(nonAiPrs));
    // Os PRs sem vínculo saíram das duas coortes; contá-los uma vez só é o que o leitor precisa
    // para saber sobre quanta coisa a comparação foi feita.
    long untyped = Math.max(aiPrs.untypedExcluded(), nonAiPrs.untypedExcluded());
    return new Impact(value, new Coverage(ai, ai + non), withAi, withoutAi, untyped);
  }

  /** How much faster (%) the AI cohort's cycle time is than the non-AI cohort's. */
  private static double fasterPct(double nonAi, double ai) {
    return nonAi == 0.0 ? 0.0 : (nonAi - ai) / nonAi * 100.0;
  }

  private List<Double> seriesValues(
      String nodeId, Period period, boolean aiAssisted, WorkTypeFilter workTypes) {
    return metrics.cohortSeries(CYCLE_TIME, nodeId, period, aiAssisted, workTypes).points().stream()
        .map(p -> p.value().value())
        .toList();
  }

  private static double lastValue(MetricSeries s) {
    List<SeriesPoint> pts = s.points();
    return pts.isEmpty() ? 0.0 : pts.get(pts.size() - 1).value().value();
  }

  private Map<String, MetricCard> cardsByKey(
      String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers) {
    Map<String, MetricCard> byKey = new LinkedHashMap<>();
    for (MetricCard card : metrics.cards(nodeId, period, workTypes, containers)) {
      byKey.put(card.definition().key(), card);
    }
    return byKey;
  }

  private static double value(Map<String, MetricCard> cards, String key) {
    MetricCard c = cards.get(key);
    return c == null ? 0.0 : c.current().value();
  }

  private List<Child> children(String nodeId, Period period) {
    if (nodeId == null || nodeId.equals("all")) {
      return structure.findVerticals().stream()
          .filter(v -> v.existedFrom(period.start()))
          .map(v -> new Child(v.id(), v.name()))
          .toList();
    }
    if (nodeId.startsWith("v:")) {
      return structure.findTeams().stream()
          .filter(t -> t.verticalId().equals(nodeId) && t.existedFrom(period.start()))
          .map(t -> new Child(t.id(), t.name()))
          .toList();
    }
    if (nodeId.startsWith("t:")) {
      // As pessoas do próprio time. Não é ranking público: quem não pode ver a pessoa
      // individualmente não a recebe (o filtro fica na borda web, como no heatmap).
      return structure.findPeople().stream()
          .filter(p -> p.currentTeamId().filter(nodeId::equals).isPresent())
          .map(p -> new Child(p.id(), p.name()))
          .toList();
    }
    return List.of(); // pessoa → nenhum ranking: seria compará-la com os colegas
  }

  private static String childType(String nodeId) {
    if (nodeId == null || nodeId.equals("all")) {
      return "vertical";
    }
    if (nodeId.startsWith("v:")) {
      return "team";
    }
    if (nodeId.startsWith("t:")) {
      return "person";
    }
    return null;
  }

  private record Child(String id, String label) {}

  private record Impact(
      MetricValue value,
      Coverage coverage,
      List<Double> withAi,
      List<Double> withoutAi,
      long untypedExcluded) {}
}
