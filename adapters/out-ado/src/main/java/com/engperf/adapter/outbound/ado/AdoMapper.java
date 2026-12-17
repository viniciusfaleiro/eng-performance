package com.engperf.adapter.outbound.ado;

import com.engperf.domain.config.ImpedimentConvention;
import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.metrics.WorkType;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Pure mapping of Azure DevOps REST payloads (api-version 7.1) to {@link RawEvent}, filling the
 * {@code detail} keys the metric groups consume. Org-shaped derivations are tuned against a real
 * org.
 */
final class AdoMapper {

  private AdoMapper() {}

  /**
   * A pull request → one PR event; {@code commits} feed the coding time, flow ratio and PR size.
   * {@code aiAssisted} is decided by the caller from those commits — a PR carries no marking of its
   * own, and deciding it here would need an HTTP client this mapper deliberately does not have. The
   * same goes for {@code votes}: the vote history lives in a separate endpoint.
   */
  static RawEvent pullRequest(
      JsonNode pr,
      JsonNode commits,
      boolean aiAssisted,
      VoteHistory votes,
      OptionalInt changedFiles,
      Set<WorkType> workTypes,
      String webBase) {
    Instant created = instant(pr, "creationDate");
    Instant closed = pr.hasNonNull("closedDate") ? instant(pr, "closedDate") : created;
    double cycleH = hoursBetween(created, closed);
    String author = identity(pr.path("createdBy"));

    Map<String, String> detail = new HashMap<>();
    detail.put("cycle_h", num(cycleH));
    detail.put("first_pass", votes.firstPass() ? "1" : "0");
    detail.put("repo", pr.path("repository").path("name").asText(""));
    detail.put("summary", pr.path("title").asText(""));
    detail.put("url", prLink(webBase, pr));
    applyCommitStats(detail, commits, cycleH);
    AdoWorkTypes.apply(detail, workTypes);
    // Só quando existe. Sem a contagem o PR cai fora do PR Size e derruba a cobertura dele, que é a
    // leitura certa: a medida não existe. Preencher com qualquer substituto — como a contagem de
    // commits, que é o que este mapper fazia — põe um número plausível no mesmo campo e na mesma
    // unidade, e aí nada na tela consegue revelar que a medição está faltando.
    changedFiles.ifPresent(n -> detail.put("files", Integer.toString(n)));

    return new RawEvent(
        "pr:" + pr.path("pullRequestId").asLong(),
        EventType.PR,
        closed,
        null,
        author,
        cycleH, // numericValue → pr_review_time reads it
        "review",
        aiAssisted,
        detail);
  }

  /**
   * From the PR's commits: {@code coding_h} = first→last commit and flow {@code num/den} =
   * coding/cycle. A PR with no commit data is excluded from flow_efficiency (num=den=0).
   *
   * <p>Size is not derived here. It used to be — {@code changeCounts} when present, the commit
   * count otherwise — and the fallback was the whole bug: {@code changeCounts} never arrives on a
   * commit list, so every pull request reported its number of commits under a key called {@code
   * lines}. The count now comes resolved from the caller, which is the only place that can ask for
   * it.
   */
  private static void applyCommitStats(
      Map<String, String> detail, JsonNode commits, double cycleH) {
    Instant first = null;
    Instant last = null;
    int count = 0;
    for (JsonNode c : commits.path("value")) {
      Instant at = commitDate(c);
      if (at == null) {
        continue;
      }
      count++;
      first = (first == null || at.isBefore(first)) ? at : first;
      last = (last == null || at.isAfter(last)) ? at : last;
    }
    if (count == 0) {
      detail.put("num", "0"); // no commit data → contributes nothing to flow_efficiency
      detail.put("den", "0");
      return;
    }
    double codingH = hoursBetween(first, last);
    detail.put("coding_h", num(codingH));
    detail.put("num", num(codingH)); // flow_efficiency numerator = active coding time
    detail.put("den", num(cycleH)); //                  denominator = whole cycle
  }

  private static Instant commitDate(JsonNode c) {
    JsonNode author = c.path("author");
    if (author.hasNonNull("date")) {
      return parseInstant(author.path("date").asText());
    }
    JsonNode committer = c.path("committer");
    return committer.hasNonNull("date") ? parseInstant(committer.path("date").asText()) : null;
  }

  /**
   * A pull request's reviewer votes → one REVIEW event each (given by the reviewer). {@code votes}
   * carries whether anyone asked for changes at any point: a reviewer who rejected and then
   * approved shows only the approval on the PR object, and reporting just that would erase the
   * review work that actually happened.
   */
  static List<RawEvent> reviews(
      JsonNode pr, VoteHistory votes, Set<WorkType> workTypes, String webBase) {
    List<RawEvent> out = new ArrayList<>();
    String author = identity(pr.path("createdBy"));
    Instant when =
        pr.hasNonNull("closedDate") ? instant(pr, "closedDate") : instant(pr, "creationDate");
    long prId = pr.path("pullRequestId").asLong();
    for (JsonNode r : pr.path("reviewers")) {
      int vote = r.path("vote").asInt(0);
      if (vote == 0) {
        continue; // no explicit vote → not a review action
      }
      Map<String, String> detail = new HashMap<>();
      boolean askedForChanges = vote < 5 || votes.changesRequested();
      detail.put("decision", askedForChanges ? "changes_requested" : "approved");
      detail.put("comments", Integer.toString(r.path("commentCount").asInt(0)));
      detail.put("author", author);
      // A review has no standalone record in Azure DevOps — its link is the pull request's.
      detail.put("summary", pr.path("title").asText(""));
      detail.put("url", prLink(webBase, pr));
      AdoWorkTypes.apply(detail, workTypes);
      out.add(
          new RawEvent(
              "review:" + prId + ":" + identity(r),
              EventType.REVIEW,
              when,
              null,
              identity(r),
              null,
              null,
              false,
              detail));
    }
    return out;
  }

  /**
   * A commit → one COMMIT event; {@code isAi} decides the AI flag from the commit message and
   * {@code workTypes} are the categories of the work items its pull request is linked to — empty
   * for a commit that reached no pull request we read, which then carries no work type at all.
   */
  static RawEvent commit(JsonNode c, String repo, Predicate<String> isAi, Set<WorkType> workTypes) {
    String message = c.path("comment").asText("");
    Map<String, String> detail = new HashMap<>();
    detail.put("repo", repo);
    detail.put("summary", firstLine(message));
    detail.put("url", c.path("remoteUrl").asText(""));
    AdoWorkTypes.apply(detail, workTypes);
    return new RawEvent(
        "commit:" + c.path("commitId").asText(),
        EventType.COMMIT,
        instant(c.path("author"), "date"),
        null,
        identityEmail(c.path("author")),
        null,
        null,
        isAi.test(message),
        detail);
  }

  /**
   * A build Timeline "Stage" record matching the production rule → one DEPLOY event (stage name,
   * result and timing from {@code stageRecord}; repo and trigger from {@code build}). Empty when
   * the stage isn't production or hasn't finished.
   */
  static Optional<RawEvent> deploy(JsonNode build, JsonNode stageRecord, String productionStage) {
    String stage = stageRecord.path("name").asText(stageRecord.path("identifier").asText(""));
    if (!matchesProduction(stage, productionStage)) {
      return Optional.empty();
    }
    String result = stageRecord.path("result").asText("");
    if (result.isBlank()) {
      return Optional.empty(); // stage skipped/pending/still running → not a deploy yet
    }
    boolean failed = !"succeeded".equalsIgnoreCase(result);
    Instant queued =
        build.hasNonNull("queueTime")
            ? instant(build, "queueTime")
            : instant(stageRecord, "startTime");
    Instant finished =
        stageRecord.hasNonNull("finishTime")
            ? instant(stageRecord, "finishTime")
            : instant(build, "finishTime");
    Map<String, String> detail = new HashMap<>();
    detail.put("outcome", failed ? "failed" : "success");
    detail.put("num", failed ? "1" : "0"); // CFR numerator
    detail.put("den", "1");
    detail.put("stage", stage);
    detail.put("summary", build.path("buildNumber").asText(stage));
    detail.put("url", webLink(build));
    return Optional.of(
        new RawEvent(
            "deploy:" + build.path("id").asText() + ":" + stageRecord.path("id").asText(),
            EventType.DEPLOY,
            finished,
            build
                .path("repository")
                .path("name")
                .asText(build.path("pipeline").path("name").asText("")),
            null,
            hoursBetween(queued, finished), // lead time: trigger → production finish
            null,
            false,
            detail));
  }

  /**
   * A work item → one WORKITEM event, its flow measures reconstructed from the state history and
   * corrected by the impediment overlay {@code impediment} describes. The deep-link is built from
   * {@code org} (already URL-path-encoded by the caller) and the item's <em>own</em> project — the
   * workitems batch GET carries no {@code _links.web.href} to reuse.
   */
  static RawEvent workItem(
      JsonNode wi,
      JsonNode updates,
      Function<String, Segment> classify,
      Instant now,
      String org,
      ParentRef parent,
      ImpedimentConvention impediment) {
    JsonNode f = wi.path("fields");
    String parentAdoType = parent.adoType();
    String parentAdoId = parent.adoId();
    Instant created = f.hasNonNull("System.CreatedDate") ? instant(f, "System.CreatedDate") : null;
    String id = wi.path("id").asText();
    Map<String, String> detail = new HashMap<>();
    String adoType = f.path("System.WorkItemType").asText("");
    detail.put("type", AdoWorkTypes.category(adoType, parentAdoType).key());
    // O tipo cru, além da categoria mapeada: sem ele ninguém consegue responder "quais tipos este
    // time usa?" a partir dos nossos dados, e toda revisão do mapeamento vira palpite. Também é o
    // que torna visível um tipo customizado novo, que hoje cairia calado no default.
    detail.put("ado_type", adoType);
    // O tipo caiu no padrão por não estar na tabela? Então a categoria é um chute honesto, e dizer
    // isso no próprio evento é o que impede "Docs/Outros" de virar o esconderijo de todo tipo novo
    // que um time inventa.
    if (!AdoWorkTypes.isMapped(adoType, parentAdoType)) {
      detail.put("type_unmapped", "1");
    }
    if (parentAdoType != null && !parentAdoType.isBlank()) {
      detail.put("ado_parent_type", parentAdoType);
    }
    // O pai, e não só o tipo dele: é a única aresta que permite perguntar "este item tem filhas?",
    // que é o que separa contêiner de trabalho. A aresta fica no filho de propósito — assim um pai
    // deletado, sem permissão ou de projeto que não ingerimos não apaga a resposta.
    //
    // Guardado como id de evento (o mesmo "wi:<id>" que este mapper gera), não como id cru do ADO:
    // assim quem lê o índice de pais compara direto com o id do evento, e o formato do id continua
    // conhecido só aqui, em vez de ser remontado na aplicação e no adapter de persistência.
    if (parentAdoId != null && !parentAdoId.isBlank()) {
      detail.put("parent_event_id", "wi:" + parentAdoId);
    }
    detail.put("summary", f.path("System.Title").asText(""));
    // O projeto do item, e não o que estava sendo sincronizado. A leitura em lote dos work items é
    // da organização inteira: ela devolve qualquer id que receba, de qualquer projeto, sem
    // reclamar. Carimbar esses itens com o projeto da vez produzia link que abria o item certo sob
    // o nome errado — e o drill-down existe justamente para o time conferir se acredita no número.
    String itemProject = f.path("System.TeamProject").asText("");
    if (!itemProject.isBlank()) {
      detail.put("ado_project", itemProject);
    }
    // Sem o projeto do item, a forma por id: o Azure DevOps resolve work item na organização
    // inteira, então ela abre o item certo sempre. O projeto na URL é enfeite que só serve a errar.
    detail.put(
        "url",
        (itemProject.isBlank() ? org : org + "/" + encodePath(itemProject))
            + "/_workitems/edit/"
            + id);
    Instant changed = f.hasNonNull("System.ChangedDate") ? instant(f, "System.ChangedDate") : null;
    WorkItemFlow flow = WorkItemFlow.of(id, updates, classify, created, changed, now, impediment);
    Instant occurred =
        flow.completion() != null ? flow.completion() : instant(f, "System.ChangedDate");
    flow.fill(detail);
    return new RawEvent(
        "wi:" + id,
        EventType.WORKITEM,
        occurred,
        null,
        identity(f.path("System.AssignedTo")),
        null, // WORKITEM metrics read named detail keys, not numericValue
        null,
        false,
        detail);
  }

  // ---- helpers ----

  static boolean matchesProduction(String stage, String rule) {
    String s = singleSpaced(stage).toLowerCase(Locale.ROOT);
    String r = rule == null ? "" : singleSpaced(rule).toLowerCase(Locale.ROOT);
    if (r.isEmpty()) {
      // No explicit rule: match the common production spellings. "prd" (without the "o") is a
      // frequent convention and is NOT a substring of "prod", so check for it explicitly.
      return s.contains("prod") || s.contains("prd");
    }
    // Both ends normalised the same way: a rule saved as "Deploy to   \n  PRD" (pasted with a line
    // break) or a stage named with doubled spaces must still match "Deploy to PRD".
    return s.equals(r) || s.contains(r);
  }

  private static String singleSpaced(String value) {
    return value.strip().replaceAll("\\s+", " ");
  }

  /** Path-encodes one segment; a project name may carry spaces ("Core Cards"). */
  private static String encodePath(String segment) {
    return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
  }

  private static String identity(JsonNode person) {
    String unique = person.path("uniqueName").asText("");
    return unique.isBlank() ? person.path("id").asText("") : unique;
  }

  private static String identityEmail(JsonNode author) {
    return author.path("email").asText(author.path("name").asText(""));
  }

  /**
   * The pull request's address, built from the repository and the id.
   *
   * <p>Not read from {@code _links.web.href}: the list endpoint the sync reads does not carry it,
   * so every pull request came out with an empty address and every drill-down row unclickable — a
   * list that exists to be checked item by item, and whose items did not open. Building it also
   * makes the address the same in every environment, instead of present or absent depending on
   * which endpoint answered.
   */
  private static String prLink(String webBase, JsonNode pr) {
    String id = pr.path("pullRequestId").asText("");
    if (webBase == null || webBase.isBlank() || id.isEmpty()) {
      return webLink(pr); // sem base conhecida, o que o payload tiver é melhor que nada
    }
    return webBase + "/pullrequest/" + id;
  }

  private static String webLink(JsonNode node) {
    return node.path("_links").path("web").path("href").asText("");
  }

  private static Instant instant(JsonNode node, String field) {
    return Instant.parse(node.path(field).asText());
  }

  static Instant parseInstant(String raw) {
    try {
      return Instant.parse(raw);
    } catch (RuntimeException e) {
      return null;
    }
  }

  static double hoursBetween(Instant a, Instant b) {
    return Math.max(0, Duration.between(a, b).toMinutes()) / 60.0;
  }

  static String num(double v) {
    return Double.toString(Math.round(v * 100.0) / 100.0);
  }

  private static String firstLine(String s) {
    int nl = s.indexOf('\n');
    return nl < 0 ? s : s.substring(0, nl);
  }
}
