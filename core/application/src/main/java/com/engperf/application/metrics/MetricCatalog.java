package com.engperf.application.metrics;

import com.engperf.domain.metrics.Aggregation;
import com.engperf.domain.metrics.AttributionScope;
import com.engperf.domain.metrics.Direction;
import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.MetricDefinition;
import com.engperf.domain.metrics.MetricExplanation;
import com.engperf.domain.metrics.Occupation;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.metrics.TierBands;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The metric catalog. Non-DORA metrics are representative S3 samples; the four DORA metrics carry
 * benchmark {@link TierBands}. Lead Time reads each deploy's lead hours ({@code value}); MTTR reads
 * only recovery deploys via the {@code recovery_hours} measure; CFR reads {@code num/den} that the
 * source derives from the deploy outcome. The Fluxo/IA slices (S5/S6) add their own metrics.
 */
public final class MetricCatalog {

  /** The DORA metrics in dashboard order. */
  public static final List<String> DORA = List.of("deploy_freq", "lead_time", "cfr", "mttr");

  /** The Fluxo metrics in dashboard-card order: board delivery metrics, then code drill-downs. */
  public static final List<String> FLUXO =
      List.of(
          "cycle_time",
          "throughput",
          "flow_lead_time",
          "wip",
          "flow_efficiency",
          "pr_review_time",
          "pr_size");

  /**
   * The volume metrics, shown after the Fluxo cards. Deliberately a list of its own: the comparison
   * heatmap builds its columns from {@link #FLUXO}, and ranking teams publicly by commit volume is
   * a gameable proxy we do not want. Keeping these out of {@code FLUXO} makes that exclusion the
   * default instead of something the heatmap has to remember to filter.
   */
  public static final List<String> VOLUME = List.of("commit_count", "pr_count");

  /** The cycle-time segments, in flow order — from the work item's own board states. */
  public static final List<String> PHASES = List.of("waiting_time", "active_time", "review_time");

  /** The IA metrics in dashboard-card order (impact is composed, not a raw engine metric). */
  public static final List<String> IA = List.of("ai_share", "ai_adoption");

  /**
   * AI Impact is not a raw engine metric: it compares cycle time across the AI and non-AI cohorts.
   * This definition carries only its label/unit/direction for the dashboard; the value is composed
   * by {@link AiDashboardService} from the two cohort series.
   */
  public static final MetricDefinition AI_IMPACT =
      new MetricDefinition(
              "ai_impact",
              "Cycle time mais rápido c/ IA",
              "ia",
              EventType.PR,
              AttributionScope.PERSON,
              Aggregation.RATIO,
              "%",
              Direction.HIGHER_BETTER)
          .withExplanation(MetricExplanations.texts().get("ai_impact"));

  private static final List<MetricDefinition> DECLARED =
      MetricExplanations.attach(
          List.of(
              // ---- Fluxo / IA samples (no tiers) ----
              new MetricDefinition(
                  // Throughput = count of work items completed (terminal) in the period, via the
                  // `completed` population; a work item is the unit of delivered value, not a PR.
                  "throughput",
                  "Throughput",
                  "fluxo",
                  EventType.WORKITEM,
                  AttributionScope.PERSON,
                  Aggregation.SUM,
                  "itens",
                  Direction.HIGHER_BETTER),
              new MetricDefinition(
                  "pr_review_time",
                  "PR Review Time",
                  "fluxo",
                  EventType.PR,
                  AttributionScope.PERSON,
                  Aggregation.MEDIAN,
                  "h",
                  Direction.LOWER_BETTER),
              new MetricDefinition(
                  "ai_share",
                  "% de commits com IA",
                  "ia",
                  EventType.COMMIT,
                  AttributionScope.PERSON,
                  Aggregation.RATIO,
                  "%",
                  Direction.HIGHER_BETTER),
              new MetricDefinition(
                  "ai_adoption",
                  "Adoção de IA (devs)",
                  "ia",
                  EventType.COMMIT,
                  AttributionScope.PERSON,
                  Aggregation.DISTINCT_RATIO,
                  "%",
                  Direction.HIGHER_BETTER),
              // WIP = quantos work items estiveram em progresso em algum momento do período.
              //
              // É a única métrica do catálogo que ocupa um intervalo em vez de um instante, e por
              // isso se declara: o item entra pelo período que o trabalho dele atravessa, não pela
              // data do registro. Contado pela data, um item deixado em progresso e intocado
              // carrega
              // uma data velha e sumia de todo período recente — a métrica que existe para expor
              // trabalho parado ficava cega exatamente para o trabalho que parou.
              //
              // Contagem, e não soma de horas: muitos itens simultâneos não podem inflá-la.
              new MetricDefinition(
                      "wip",
                      "Work in Progress",
                      "fluxo",
                      EventType.WORKITEM,
                      AttributionScope.PERSON,
                      Aggregation.SUM,
                      "itens",
                      Direction.LOWER_BETTER)
                  .over(Occupation.COMMITTED),
              // ---- Fluxo (S5): cycle time + phases, PR size, flow efficiency ----
              new MetricDefinition(
                      // Cycle Time = median of the work item's first-active → terminal duration.
                      "cycle_time",
                      "Cycle Time",
                      "fluxo",
                      EventType.WORKITEM,
                      AttributionScope.PERSON,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .reading("cycle_h"),
              new MetricDefinition(
                      // Flow Lead Time = median of creation → completion; distinct from DORA
                      // lead_time.
                      "flow_lead_time",
                      "Lead Time (fluxo)",
                      "fluxo",
                      EventType.WORKITEM,
                      AttributionScope.PERSON,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .reading("lead_h"),
              new MetricDefinition(
                      "active_time",
                      "Ativo",
                      "fluxo",
                      EventType.WORKITEM,
                      AttributionScope.PERSON,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .reading("active_h"),
              new MetricDefinition(
                      "waiting_time",
                      "Espera",
                      "fluxo",
                      EventType.WORKITEM,
                      AttributionScope.PERSON,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .reading("wait_h"),
              new MetricDefinition(
                      "review_time",
                      "Review",
                      "fluxo",
                      EventType.WORKITEM,
                      AttributionScope.PERSON,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .reading("review_h"),
              new MetricDefinition(
                      "pr_size",
                      "PR Size (médio)",
                      "fluxo",
                      EventType.PR,
                      AttributionScope.PERSON,
                      Aggregation.MEDIAN,
                      // Arquivos do diff do próprio PR — o número da aba Files —, e não a soma
                      // dos commits: commit de merge dentro do PR trazia todos os arquivos da
                      // outra branch, e arquivo tocado em cinco commits contava cinco. Um PR de 5
                      // arquivos era reportado como 2309.
                      //
                      // E arquivos, não linhas: linha alterada não existe no Git REST do Azure
                      // DevOps — nem GitCommit, nem GitCommitRef, nem GitChange têm o campo.
                      "arquivos",
                      Direction.LOWER_BETTER)
                  .reading("files"),
              new MetricDefinition(
                  // Flow Efficiency = working time / (working + wait) over the work item's board
                  // life.
                  "flow_efficiency",
                  "Flow Efficiency",
                  "fluxo",
                  EventType.WORKITEM,
                  AttributionScope.PERSON,
                  Aggregation.RATIO,
                  "%",
                  Direction.HIGHER_BETTER),
              // Code drill-downs kept on the PR: the AI dashboard compares AI vs non-AI over these
              // (the AI flag lives on commits/PRs, not work items). Not shown as Fluxo cards.
              new MetricDefinition(
                      "code_cycle_time",
                      "Cycle Time (código)",
                      "fluxo",
                      EventType.PR,
                      AttributionScope.PERSON,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .reading("cycle_h"),
              new MetricDefinition(
                  "code_throughput",
                  "PRs concluídos",
                  "fluxo",
                  EventType.PR,
                  AttributionScope.PERSON,
                  Aggregation.SUM,
                  "PRs",
                  Direction.HIGHER_BETTER),
              // ---- Volume: how much code work passed through, next to what got delivered ----
              new MetricDefinition(
                  // Every commit in the period — no completion filter, so this contrasts with
                  // Throughput (completed work items) instead of restating it.
                  "commit_count",
                  "Commits",
                  "fluxo",
                  EventType.COMMIT,
                  AttributionScope.PERSON,
                  Aggregation.SUM,
                  "commits",
                  Direction.HIGHER_BETTER),
              new MetricDefinition(
                  // Distinct from `code_throughput` on purpose: that one is the AI dashboard's
                  // cohort
                  // denominator and owns its own label/population. Sharing one definition would
                  // couple
                  // the two dashboards — changing either would break the other.
                  "pr_count",
                  "Pull Requests",
                  "fluxo",
                  EventType.PR,
                  AttributionScope.PERSON,
                  Aggregation.SUM,
                  "PRs",
                  Direction.HIGHER_BETTER),
              // ---- DORA (with benchmark tiers) ----
              new MetricDefinition(
                      "deploy_freq",
                      "Deployment Frequency",
                      "dora",
                      EventType.DEPLOY,
                      AttributionScope.REPO,
                      Aggregation.SUM,
                      "deploys",
                      Direction.HIGHER_BETTER)
                  .graded(new TierBands(1.0, 1.0 / 7.0, 1.0 / 30.0)),
              new MetricDefinition(
                      "lead_time",
                      "Lead Time for Changes",
                      "dora",
                      EventType.DEPLOY,
                      AttributionScope.REPO,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .graded(new TierBands(24, 168, 720)),
              new MetricDefinition(
                      "cfr",
                      "Change Failure Rate",
                      "dora",
                      EventType.DEPLOY,
                      AttributionScope.REPO,
                      Aggregation.RATIO,
                      "%",
                      Direction.LOWER_BETTER)
                  .graded(new TierBands(0.15, 0.30, 0.45)),
              new MetricDefinition(
                      "mttr",
                      "Mean Time to Restore",
                      "dora",
                      EventType.DEPLOY,
                      AttributionScope.REPO,
                      Aggregation.MEDIAN,
                      "h",
                      Direction.LOWER_BETTER)
                  .reading("recovery_hours")
                  .graded(new TierBands(1, 24, 168))));

  private static final List<MetricDefinition> DEFINITIONS = ReportBands.attach(DECLARED);

  /**
   * How attribution works — identical for every metric, so the UI says it once per explanation
   * instead of every definition repeating it.
   */
  public String attributionNote() {
    return MetricExplanations.attribution();
  }

  /**
   * Explanations for the charts and panels that are not a single metric, keyed by view. Same shape
   * as a metric's explanation, so the UI renders both with one component.
   */
  public Map<String, MetricExplanation> viewExplanations() {
    return ViewExplanations.all();
  }

  public List<MetricDefinition> all() {
    // Defensive copy: the list is assembled by MetricExplanations.attach, and static analysis
    // cannot see through the call to prove it is immutable. 21 entries — the copy is free.
    return List.copyOf(DEFINITIONS);
  }

  public Optional<MetricDefinition> find(String key) {
    return DEFINITIONS.stream().filter(d -> d.key().equals(key)).findFirst();
  }

  public List<MetricDefinition> dora() {
    return byKeys(DORA);
  }

  public List<MetricDefinition> fluxo() {
    return byKeys(FLUXO);
  }

  public List<MetricDefinition> phases() {
    return byKeys(PHASES);
  }

  /** The volume metrics ({@code commit_count}, {@code pr_count}) — see {@link #VOLUME}. */
  public List<MetricDefinition> volume() {
    return byKeys(VOLUME);
  }

  /** The IA metrics that come straight from the engine ({@code ai_share}, {@code ai_adoption}). */
  public List<MetricDefinition> ia() {
    return byKeys(IA);
  }

  private List<MetricDefinition> byKeys(List<String> keys) {
    return keys.stream().map(this::find).flatMap(Optional::stream).toList();
  }

  /**
   * The event population a metric aggregates over — a filter beyond its event type. Throughput and
   * Cycle Time count only **completed** work items; WIP counts only **in-progress** ones; every
   * other metric aggregates its whole event type. The engine already supports a population
   * predicate (used for the AI cohort); this wires it per metric.
   */
  public Predicate<RawEvent> population(String key) {
    return POPULATIONS.getOrDefault(key, e -> true);
  }

  private static final Map<String, Predicate<RawEvent>> POPULATIONS =
      Map.of(
          "throughput", completed(),
          "cycle_time", completed(),
          "flow_lead_time", completed(),
          // O WIP não filtra mais por "está aberto": quem decide o período é a sobreposição do
          // intervalo, e um item concluído dentro do período esteve em progresso nele. O que a
          // população garante é só que o item chegou a entrar em estado de trabalho — quem nunca
          // saiu do backlog não tem intervalo nenhum e não é trabalho em progresso.
          "wip", e -> e.detail().containsKey("spans") || e.detail().containsKey("in_progress"),
          // A eficiência conta todo item concluído: item inacabado tem medida parcial, que ainda
          // pode andar nos dois sentidos, e item sem histórico aproveitável não recebe num/den,
          // caindo nos defaults do motor (0 sobre 1) sem puxar a razão para baixo.
          "flow_efficiency", completed(),
          // As fases contam o item concluído que TEM ciclo — a população do card de Cycle Time, de
          // verdade. "Concluído" sozinho não era: o item fechado sem passar por trabalho não grava
          // cycle_h e sai do card por medida ausente, mas grava active_h = wait_h = review_h = 0 e
          // entrava aqui, porque zero não é ausência. Num time que fecha task sem mover no board
          // esses zeros são maioria, e as medianas das fases iam para perto de zero ao lado de um
          // Cycle Time de 21 h — o sintoma que ninguém conseguia explicar olhando a tela.
          "active_time", cycled(),
          "waiting_time", cycled(),
          "review_time", cycled());

  private static Predicate<RawEvent> completed() {
    return e -> "1".equals(e.detail().get("completed"));
  }

  /** Concluído <em>e</em> com ciclo: entrou em estado de trabalho antes de terminar. */
  private static Predicate<RawEvent> cycled() {
    return completed().and(e -> e.detail().containsKey("cycle_h"));
  }
}
