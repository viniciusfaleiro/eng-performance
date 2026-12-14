package com.engperf.application.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.engperf.application.port.outbound.EventStorePort;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.Frequency;
import com.engperf.domain.metrics.Period;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.structure.CommitterIdentity;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ComparisonHeatmapServiceTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-06-30T12:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate JAN1 = LocalDate.of(2026, 1, 1);
  private static final List<String> COLUMN_ORDER =
      List.of(
          "deploy_freq",
          "lead_time",
          "cfr",
          "mttr",
          "cycle_time",
          "throughput",
          "flow_lead_time",
          "wip",
          "flow_efficiency",
          "pr_review_time",
          "pr_size",
          "ai_share",
          "ai_adoption",
          "ai_impact");

  private final FakeStructure structure = new FakeStructure();
  private final FakeEvents events = new FakeEvents();
  private final MetricCatalog catalog = new MetricCatalog();
  private final MetricsService metrics = new MetricsService(structure, events, catalog, CLOCK);
  private final AiDashboardService ai = new AiDashboardService(metrics, catalog, structure);
  private final ComparisonHeatmapService heatmap =
      new ComparisonHeatmapService(metrics, catalog, structure, ai);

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

  /** O período corrente do relógio fixo do teste. */
  private static Period period(Frequency f) {

    return Period.of(f, LocalDate.now(CLOCK));
  }

  @Test
  void matrixIsChildrenByAllMetricsInCatalogOrder() {
    baseStructure();
    events.add(pr("id-ana"));
    events.add(pr("id-bruno"));
    events.add(pr("id-carla"));

    var h = heatmap.heatmap("all", period(Frequency.MONTHLY), "times");
    // O WIP sai fora do diário: coluna que não pode ser comparada é pior que coluna ausente numa
    // matriz cuja única afordância é comparar.
    assertThat(h.metrics())
        .extracting(HeatmapMetric::key)
        .containsExactlyElementsOf(COLUMN_ORDER.stream().filter(k -> !k.equals("wip")).toList());
    // Default overview scope compares the teams.
    assertThat(h.rows()).extracting(HeatmapRow::nodeId).containsExactly("t:checkout", "t:core");
    assertThat(h.rows())
        .allSatisfy(r -> assertThat(r.values()).hasSize(COLUMN_ORDER.size() - 1)); // sem o WIP
    assertThat(h.rows()).extracting(HeatmapRow::rowType).containsOnly("Time");
  }

  /**
   * An archived team stays in the periods in which it existed and leaves the ones that start after
   * its archive date — in the heatmap and in the dashboards' child lists alike.
   */
  @Test
  void anArchivedTeamIsListedOnlyInPeriodsThatStartUpToItsArchiveDate() {
    baseStructure();
    structure.teams.set(1, structure.teams.get(1).archive(LocalDate.of(2026, 5, 20)));
    structure.verticals.set(1, structure.verticals.get(1).archive(LocalDate.of(2026, 5, 20)));
    events.add(pr("id-ana"));

    Period may = Period.of(Frequency.MONTHLY, LocalDate.of(2026, 5, 10));
    Period june = Period.of(Frequency.MONTHLY, LocalDate.of(2026, 6, 10));

    assertThat(heatmap.heatmap("all", may, "times").rows())
        .extracting(HeatmapRow::nodeId)
        .containsExactly("t:checkout", "t:core");
    assertThat(heatmap.heatmap("all", june, "times").rows())
        .extracting(HeatmapRow::nodeId)
        .containsExactly("t:checkout");
    assertThat(heatmap.heatmap("all", june, "verticais").rows())
        .extracting(HeatmapRow::nodeId)
        .containsExactly("v:pag");
    assertThat(heatmap.heatmap("v:plat", may, "times").rows())
        .extracting(HeatmapRow::nodeId)
        .containsExactly("t:core");
    assertThat(heatmap.heatmap("v:plat", june, "times").rows()).isEmpty();
  }

  /**
   * Product decision, not an accident of ordering: ranking teams publicly by commit volume is a
   * gameable proxy, so the volume metrics live in their own catalog list and never become columns.
   */
  @Test
  void volumeMetricsAreNeverHeatmapColumns() {
    baseStructure();
    events.add(pr("id-ana"));

    for (String scope : List.of("times", "verticais")) {
      assertThat(heatmap.heatmap("all", period(Frequency.MONTHLY), scope).metrics())
          .as("heatmap columns for scope %s", scope)
          .extracting(HeatmapMetric::key)
          .doesNotContain("commit_count", "pr_count");
    }
  }

  @Test
  void aCellEqualsTheSameNodesDashboardCard() {
    baseStructure();
    events.add(doneItem("id-ana"));
    events.add(doneItem("id-ana"));
    events.add(doneItem("id-bruno"));

    var h = heatmap.heatmap("all", period(Frequency.MONTHLY), "times");
    int throughputCol = COLUMN_ORDER.indexOf("throughput");
    double cell =
        h.rows().stream()
            .filter(r -> r.nodeId().equals("t:checkout"))
            .findFirst()
            .orElseThrow()
            .values()
            .get(throughputCol);
    double card =
        metrics.cards("t:checkout", period(Frequency.MONTHLY)).stream()
            .filter(c -> c.definition().key().equals("throughput"))
            .mapToDouble(c -> c.current().value())
            .findFirst()
            .orElseThrow();
    assertThat(cell).isEqualTo(card).isEqualTo(3); // Ana 2 + Bruno 1
  }

  @Test
  void rowsAreNodeAware() {
    baseStructure();

    assertThat(heatmap.heatmap("all", period(Frequency.MONTHLY), "verticais").rows())
        .extracting(HeatmapRow::nodeId)
        .containsExactly("v:pag", "v:plat");
    assertThat(heatmap.heatmap("all", period(Frequency.MONTHLY), "verticais").rows())
        .extracting(HeatmapRow::rowType)
        .containsOnly("Vertical");

    assertThat(heatmap.heatmap("v:pag", period(Frequency.MONTHLY), "times").rows())
        .extracting(HeatmapRow::nodeId)
        .containsExactly("t:checkout");

    var teamRows = heatmap.heatmap("t:checkout", period(Frequency.MONTHLY), "times").rows();
    assertThat(teamRows).extracting(HeatmapRow::nodeId).containsExactly("p:ana", "p:bruno");
    assertThat(teamRows).extracting(HeatmapRow::rowType).containsOnly("Pessoa");
  }

  private RawEvent pr(String identity) {
    return new RawEvent(
        "e" + (seq++),
        EventType.PR,
        Instant.parse("2026-06-10T10:00:00Z"),
        null,
        identity,
        4.0,
        "review",
        false,
        Map.of("cycle_h", "8", "num", "6", "den", "8"));
  }

  /** A completed work item — feeds throughput/cycle_time/flow on the WORKITEM channel. */
  private RawEvent doneItem(String identity) {
    return new RawEvent(
        "w" + (seq++),
        EventType.WORKITEM,
        Instant.parse("2026-06-10T10:00:00Z"),
        null,
        identity,
        null,
        null,
        false,
        Map.of("completed", "1", "type", "feature", "cycle_h", "8", "num", "6", "den", "8"));
  }

  private static final class FakeEvents implements EventStorePort {
    private final List<RawEvent> all = new ArrayList<>();

    @Override
    public void saveAll(java.util.Collection<RawEvent> events) {
      all.addAll(events);
    }

    void add(RawEvent e) {
      all.add(e);
    }

    @Override
    public List<RawEvent> findByTypeBetween(EventType type, Instant from, Instant to) {
      return all.stream()
          .filter(e -> e.type() == type)
          .filter(e -> !e.occurredAt().isBefore(from) && e.occurredAt().isBefore(to))
          .toList();
    }

    @Override
    public List<RawEvent> findByType(EventType type) {
      return findByTypeBetween(type, Instant.MIN, Instant.MAX);
    }

    @Override
    public Set<String> parentWorkItemIds() {
      return Set.of();
    }

    @Override
    public long count() {
      return all.size();
    }
  }

  private static final class FakeStructure implements StructureRepositoryPort {
    final List<Vertical> verticals = new ArrayList<>();
    final List<Team> teams = new ArrayList<>();
    final List<Person> people = new ArrayList<>();
    final List<Repository> repositories = new ArrayList<>();
    final List<CommitterIdentity> identities = new ArrayList<>();

    @Override
    public Vertical saveVertical(Vertical v) {
      return v;
    }

    @Override
    public List<Vertical> findVerticals() {
      return verticals;
    }

    @Override
    public Optional<Vertical> findVertical(String id) {
      return verticals.stream().filter(v -> v.id().equals(id)).findFirst();
    }

    @Override
    public void deleteVertical(String id) {}

    @Override
    public Team saveTeam(Team t) {
      return t;
    }

    @Override
    public List<Team> findTeams() {
      return teams;
    }

    @Override
    public Optional<Team> findTeam(String id) {
      return teams.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    @Override
    public void deleteTeam(String id) {}

    @Override
    public Person savePerson(Person p) {
      return p;
    }

    @Override
    public List<Person> findPeople() {
      return people;
    }

    @Override
    public Optional<Person> findPerson(String id) {
      return people.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    @Override
    public void deletePerson(String id) {}

    @Override
    public Repository saveRepository(Repository r) {
      return r;
    }

    @Override
    public List<Repository> findRepositories() {
      return repositories;
    }

    @Override
    public Optional<Repository> findRepository(String key) {
      return repositories.stream().filter(r -> r.key().equals(key)).findFirst();
    }

    @Override
    public void deleteRepository(String key) {}

    @Override
    public CommitterIdentity saveIdentity(CommitterIdentity c) {
      return c;
    }

    @Override
    public List<CommitterIdentity> findIdentities() {
      return identities;
    }

    @Override
    public Optional<CommitterIdentity> findIdentity(String identity) {
      return identities.stream().filter(c -> c.identity().equals(identity)).findFirst();
    }
  }

  @Test
  void theWipColumnIsOfferedOnlyAtTheDailyFrequency() {
    baseStructure();
    events.add(pr("id-ana"));

    assertThat(heatmap.heatmap("all", period(Frequency.DAILY), "times").metrics())
        .extracting(HeatmapMetric::key)
        .contains("wip");
    assertThat(heatmap.heatmap("all", period(Frequency.MONTHLY), "times").metrics())
        .extracting(HeatmapMetric::key)
        .doesNotContain("wip");
  }

  /**
   * A coluna que não responde à seleção de contêiner tem de vir marcada: sem isso, com "Folhas"
   * ligado, as colunas de deploy e de PR ficam paradas enquanto as vizinhas se mexem, e nada na
   * matriz explica a diferença.
   */
  @Test
  void columnsSayWhetherTheyRespondToTheContainerSelection() {
    baseStructure();
    events.add(pr("id-ana"));

    var h = heatmap.heatmap("all", period(Frequency.MONTHLY), "times");

    assertThat(h.metrics())
        .filteredOn(m -> m.key().equals("cycle_time"))
        .allMatch(HeatmapMetric::containerFilterable);
    assertThat(h.metrics())
        .filteredOn(m -> List.of("deploy_freq", "pr_review_time", "pr_size").contains(m.key()))
        .isNotEmpty()
        .noneMatch(HeatmapMetric::containerFilterable);
  }
}
