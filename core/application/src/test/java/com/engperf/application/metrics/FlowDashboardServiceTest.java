package com.engperf.application.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.Frequency;
import com.engperf.domain.metrics.Period;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.structure.CommitterIdentity;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

class FlowDashboardServiceTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-06-30T12:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate JAN1 = LocalDate.of(2026, 1, 1);

  private final FakeStructure structure = new FakeStructure();
  private final FakeEvents events = new FakeEvents();
  private final MetricCatalog catalog = new MetricCatalog();
  private final MetricsService metrics = new MetricsService(structure, events, catalog, CLOCK);
  private final FlowDashboardService flow = new FlowDashboardService(metrics, catalog, structure);

  private int seq = 0;

  private void baseStructure() {
    structure.verticals.add(new Vertical("v:pag", "Pagamentos", null));
    structure.verticals.add(new Vertical("v:plat", "Plataforma", null));
    structure.teams.add(new Team("t:checkout", "Checkout", "v:pag", null, null));
    structure.teams.add(new Team("t:core", "Core", "v:plat", null, null));
    structure.people.add(Person.create("p:ana", "Ana", null, "t:checkout", JAN1));
    structure.people.add(Person.create("p:bruno", "Bruno", null, "t:checkout", JAN1));
    structure.people.add(Person.create("p:carla", "Carla", null, "t:core", JAN1));
    structure.identities.add(new CommitterIdentity("id-ana", "Ana", "p:ana", 0));
    structure.identities.add(new CommitterIdentity("id-bruno", "Bruno", "p:bruno", 0));
    structure.identities.add(new CommitterIdentity("id-carla", "Carla", "p:carla", 0));
  }

  private Map<String, FlowCard> cards(String node) {
    var m = new java.util.HashMap<String, FlowCard>();
    flow.dashboard(node, period(Frequency.MONTHLY))
        .cards()
        .forEach(c -> m.put(c.definition().key(), c));
    return m;
  }

  /** O período corrente do relógio fixo do teste. */
  private static Period period(Frequency f) {

    return Period.of(f, LocalDate.now(CLOCK));
  }

  @Test
  void cardsPhasesAndFlowEfficiency() {
    baseStructure();
    // Ana: two completed work items (board segments) + two PRs (code drill-downs pr_size/review).
    events.add(doneItem("id-ana", 4, 2, 2)); // active 4, review 2, wait 2 → cycle 8, working 6
    events.add(doneItem("id-ana", 6, 2, 2)); // active 6, review 2, wait 2 → cycle 10, working 8
    events.add(prCode("id-ana", 2, 8));
    events.add(prCode("id-ana", 2, 20));

    var dash = flow.dashboard("t:checkout", period(Frequency.MONTHLY));
    // Volume comes last: context after the delivery headline. O WIP não está aqui: ele só existe
    // na frequência diária, porque não soma entre períodos nem se compara entre tamanhos.
    assertThat(dash.cards())
        .extracting(c -> c.definition().key())
        .containsExactly(
            "cycle_time",
            "throughput",
            "flow_lead_time",
            "flow_efficiency",
            "pr_review_time",
            "pr_size",
            "commit_count",
            "pr_count");

    var byKey = cards("t:checkout");
    assertThat(byKey.get("cycle_time").value().value()).isEqualTo(9.0); // median(8,10)
    assertThat(byKey.get("throughput").value().value()).isEqualTo(2); // completed items
    assertThat(byKey.get("pr_size").value().value()).isEqualTo(14.0); // median(8,20) arquivos
    // Flow efficiency = Σworking / Σ(working+wait) = (6+8)/((6+2)+(8+2)) = 14/18.
    assertThat(byKey.get("flow_efficiency").value().value())
        .isCloseTo(14.0 / 18.0, Offset.offset(1e-9));

    // Phase breakdown = median of each board segment over the population.
    var phases = new java.util.HashMap<String, Double>();
    dash.phases().forEach(p -> phases.put(p.key(), p.hours()));
    assertThat(phases.get("waiting_time")).isEqualTo(2.0);
    assertThat(phases.get("active_time")).isEqualTo(5.0); // median(4,6)
    assertThat(phases.get("review_time")).isEqualTo(2.0);

    // A outra leitura das mesmas fatias: as horas somadas sobre os itens do período.
    var totals = new java.util.HashMap<String, Double>();
    dash.phases().forEach(p -> totals.put(p.key(), p.totalHours()));
    assertThat(totals.get("waiting_time")).isEqualTo(4.0); // 2 + 2
    assertThat(totals.get("active_time")).isEqualTo(10.0); // 4 + 6
    assertThat(totals.get("review_time")).isEqualTo(4.0); // 2 + 2
  }

  @Test
  void scatterRanksVerticalsAtOverviewNeverPeople() {
    baseStructure();
    events.add(doneItem("id-ana", 4, 2, 2));
    events.add(doneItem("id-bruno", 4, 2, 2));
    events.add(doneItem("id-carla", 4, 2, 2));

    var dash = flow.dashboard("all", period(Frequency.MONTHLY));
    assertThat(dash.childType()).isEqualTo("vertical");
    assertThat(dash.scatter()).extracting(ScatterPoint::nodeId).containsExactly("v:pag", "v:plat");
    assertThat(dash.scatter()).noneMatch(s -> s.nodeId().startsWith("p:"));
    // Pagamentos has 2 PRs (Ana+Bruno), Plataforma 1 (Carla).
    var pag =
        dash.scatter().stream().filter(s -> s.nodeId().equals("v:pag")).findFirst().orElseThrow();
    assertThat(pag.throughput()).isEqualTo(2);
    assertThat(pag.cycleTime()).isEqualTo(8.0); // median(8,8)
  }

  @Test
  void volumeCountsEveryCommitAndPrIncludingWorkThatNeverCompleted() {
    baseStructure();
    events.add(doneItem("id-ana", 4, 2, 2)); // the only completed work item
    events.add(commit("id-ana"));
    events.add(commit("id-ana"));
    events.add(commit("id-bruno"));
    events.add(prCode("id-ana", 2, 200));
    events.add(prCode("id-bruno", 2, 400)); // Bruno's PR belongs to no completed item

    var byKey = cards("t:checkout");
    assertThat(byKey.get("throughput").value().value()).isEqualTo(1); // only the completed item
    // Volume ignores completion, so it reads differently from throughput — that is the point.
    assertThat(byKey.get("commit_count").value().value()).isEqualTo(3);
    assertThat(byKey.get("pr_count").value().value()).isEqualTo(2);
  }

  @Test
  void volumeMetricsCarryNoBenchmarkTier() {
    baseStructure();
    events.add(commit("id-ana"));
    events.add(prCode("id-ana", 2, 200));

    var byKey = cards("t:checkout");
    assertThat(byKey.get("commit_count").definition().tierBands()).isEmpty();
    assertThat(byKey.get("pr_count").definition().tierBands()).isEmpty();
  }

  @Test
  void volumeCardsAreServedAtEveryLevel() {
    baseStructure();
    events.add(commit("id-ana"));
    events.add(prCode("id-ana", 2, 200));

    for (String node : List.of("all", "v:pag", "t:checkout")) {
      assertThat(flow.dashboard(node, period(Frequency.MONTHLY)).cards())
          .as("volume cards at %s", node)
          .extracting(c -> c.definition().key())
          .contains("commit_count", "pr_count");
    }
  }

  @Test
  void teamNodeHasNoScatter() {
    baseStructure();
    var dash = flow.dashboard("t:checkout", period(Frequency.MONTHLY));
    assertThat(dash.childType()).isNull();
    assertThat(dash.scatter()).isEmpty();
  }

  /** A completed work item with board segments — feeds throughput, cycle_time, flow, phases. */
  private RawEvent doneItem(String identity, double active, double review, double wait) {
    double cycle = active + review + wait;
    double working = active + review;
    Map<String, String> detail =
        Map.of(
            "completed", "1",
            "type", "feature",
            "active_h", Double.toString(active),
            "review_h", Double.toString(review),
            "wait_h", Double.toString(wait),
            "cycle_h", Double.toString(cycle),
            "lead_h", Double.toString(cycle),
            "num", Double.toString(working),
            "den", Double.toString(cycle));
    return new RawEvent(
        "w" + (seq++),
        EventType.WORKITEM,
        Instant.parse("2026-06-10T10:00:00Z"),
        null,
        identity,
        null,
        null,
        false,
        detail);
  }

  /** A bare commit — all `commit_count` needs is the event itself. */
  private RawEvent commit(String identity) {
    return new RawEvent(
        "c" + (seq++),
        EventType.COMMIT,
        Instant.parse("2026-06-10T10:00:00Z"),
        null,
        identity,
        null,
        null,
        false,
        Map.of());
  }

  /** A PR carrying the code drill-downs: numericValue = review hours, detail.files = PR size. */
  private RawEvent prCode(String identity, double review, double files) {
    return new RawEvent(
        "e" + (seq++),
        EventType.PR,
        Instant.parse("2026-06-10T10:00:00Z"),
        null,
        identity,
        review,
        "review",
        false,
        Map.of("files", Double.toString(files)));
  }

  // ---- quebra da Espera por motivo de impedimento ----

  /**
   * A quebra tem de somar a <strong>Espera exibida no board</strong> — o número do qual a gaveta
   * foi aberta. A soma bruta da população continua disponível, como contexto, em populationHours:
   * são duas perguntas, e trocá-las era o que punha 20.000 h ao lado de um board lendo zero.
   */
  @Test
  void theBreakdownAddsUpToTheWaitingShownOnTheBoard() {
    baseStructure();
    events.add(impededItem("id-ana", 10, 0, 6, Map.of("infra", 4.0)));
    events.add(impededItem("id-bruno", 10, 0, 2, Map.of("infra", 1.0, "aprovação", 1.0)));

    var dash = flow.dashboard("t:checkout", period(Frequency.MONTHLY));
    var breakdown = dash.impediments();
    double waitingShown =
        dash.phases().stream()
            .filter(p -> p.key().equals("waiting_time"))
            .mapToDouble(PhaseSlice::hours)
            .findFirst()
            .orElseThrow();

    assertThat(breakdown.populationHours()).as("a soma bruta da população").isEqualTo(8.0);
    assertThat(breakdown.waitingHours())
        .as("o total das fatias é a Espera do board")
        .isEqualTo(waitingShown);
    assertThat(breakdown.slices())
        .extracting(ImpedimentSlice::key)
        .containsExactly("infra", "aprovação", "queue");
    assertThat(breakdown.slices().stream().mapToDouble(ImpedimentSlice::hours).sum())
        .isCloseTo(waitingShown, Offset.offset(1e-9));
    assertThat(breakdown.slices().stream().mapToDouble(ImpedimentSlice::share).sum())
        .isCloseTo(100.0, Offset.offset(0.001));
  }

  /** Time que não marca impedimento: toda a espera é fila, e a cobertura diz que ninguém marcou. */
  @Test
  void aTeamThatNeverMarksImpedimentsIsAllQueueAndNoCoverage() {
    baseStructure();
    events.add(doneItem("id-ana", 10, 0, 5));

    var breakdown = flow.dashboard("t:checkout", period(Frequency.MONTHLY)).impediments();

    assertThat(breakdown.slices()).extracting(ImpedimentSlice::key).containsExactly("queue");
    assertThat(breakdown.items()).isEqualTo(1);
    assertThat(breakdown.itemsWithSignal()).isZero();
  }

  @Test
  void theCoverageCountsTheItemsCarryingASignal() {
    baseStructure();
    events.add(impededItem("id-ana", 10, 0, 4, Map.of("infra", 4.0)));
    events.add(doneItem("id-bruno", 10, 0, 1));

    var breakdown = flow.dashboard("t:checkout", period(Frequency.MONTHLY)).impediments();

    assertThat(breakdown.items()).isEqualTo(2);
    assertThat(breakdown.itemsWithSignal()).isEqualTo(1);
  }

  /** Impedimento sem motivo vai para o bucket reservado, com rótulo próprio e antes da fila. */
  @Test
  void impedimentWithoutAReasonGetsItsOwnBucket() {
    baseStructure();
    events.add(impededItem("id-ana", 10, 0, 5, Map.of("?", 3.0)));

    var breakdown = flow.dashboard("t:checkout", period(Frequency.MONTHLY)).impediments();

    assertThat(breakdown.slices())
        .extracting(ImpedimentSlice::label)
        .containsExactly("Sem motivo", "Fila do board");
  }

  /** A quebra segue o filtro de tipo de trabalho, como a fase que ela explica. */
  @Test
  void theBreakdownFollowsTheWorkTypeFilter() {
    baseStructure();
    events.add(impededItem("id-ana", 10, 0, 6, Map.of("infra", 4.0)));
    events.add(bugItem("id-bruno", 10, 4, Map.of("aprovação", 4.0)));

    var all = flow.dashboard("t:checkout", period(Frequency.MONTHLY)).impediments();
    var bugsOnly =
        flow.dashboard(
                "t:checkout",
                period(Frequency.MONTHLY),
                com.engperf.domain.metrics.WorkTypeFilter.of(
                    com.engperf.domain.metrics.WorkType.BUG))
            .impediments();

    assertThat(all.populationHours()).isEqualTo(10.0);
    assertThat(bugsOnly.populationHours()).isEqualTo(4.0);
    assertThat(bugsOnly.slices()).extracting(ImpedimentSlice::key).containsExactly("aprovação");
  }

  private RawEvent impededItem(
      String identity, double active, double review, double wait, Map<String, Double> byReason) {
    return impededItem(identity, "feature", active, review, wait, byReason);
  }

  private RawEvent bugItem(
      String identity, double active, double wait, Map<String, Double> byReason) {
    return impededItem(identity, "bug", active, 0, wait, byReason);
  }

  /** Um item concluído cuja espera traz as horas impedidas por motivo, como a ingestão grava. */
  private RawEvent impededItem(
      String identity,
      String type,
      double active,
      double review,
      double wait,
      Map<String, Double> byReason) {
    double cycle = active + review + wait;
    double working = active + review;
    Map<String, String> detail = new java.util.HashMap<>();
    detail.put("completed", "1");
    detail.put("type", type);
    detail.put("active_h", Double.toString(active));
    detail.put("review_h", Double.toString(review));
    detail.put("wait_h", Double.toString(wait));
    detail.put("cycle_h", Double.toString(cycle));
    detail.put("lead_h", Double.toString(cycle));
    detail.put("num", Double.toString(working));
    detail.put("den", Double.toString(cycle));
    byReason.forEach((reason, hours) -> detail.put("impeded:" + reason, Double.toString(hours)));
    return new RawEvent(
        "w" + (seq++),
        EventType.WORKITEM,
        Instant.parse("2026-06-10T10:00:00Z"),
        null,
        identity,
        null,
        null,
        false,
        detail);
  }

  /**
   * O WIP é contado por sobreposição: o mesmo item entra em cada período que atravessa. Semana não
   * é a soma dos dias e mês conta mais itens que dia — então ele só é oferecido no diário, onde
   * essas duas leituras erradas não têm como ser feitas.
   */
  @Test
  void wipExistsOnlyAtTheDailyFrequency() {
    baseStructure();
    events.add(doneItem("id-ana", 6, 0, 2));

    assertThat(flow.dashboard("t:checkout", period(Frequency.DAILY)).cards())
        .extracting(c -> c.definition().key())
        .contains("wip");
    assertThat(flow.dashboard("t:checkout", period(Frequency.WEEKLY)).cards())
        .extracting(c -> c.definition().key())
        .doesNotContain("wip");
    assertThat(flow.dashboard("t:checkout", period(Frequency.MONTHLY)).cards())
        .extracting(c -> c.definition().key())
        .doesNotContain("wip");
  }
}
