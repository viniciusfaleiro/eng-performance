package com.engperf.adapter.outbound.ado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.structure.Repository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * O merge de teste que o Azure DevOps recria a cada push num PR aberto não é trabalho de ninguém:
 * não vira commit. O merge de conclusão do PR é trabalho real e segue contando, com a marca de IA
 * da descrição. E a regra de stage casa mesmo com espaços divergentes nas duas pontas.
 */
class AdoTestMergeAndStageTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void dropsPullRequestTestMergesAndKeepsCompletionMergesAndNormalCommits() {
    FakeStructure structure =
        new FakeStructure(List.of(new Repository("repoA", "orgX", "ProjP", "t:1", "Production")));
    CommitsClient client = new CommitsClient();
    AdoEventSource source = new AdoEventSource(client, new FakeConfig(), structure);

    List<RawEvent> commits =
        source
            .fetchSince("tok", Instant.parse("2026-12-01T00:00:00Z"), (phase, s, c) -> {})
            .events()
            .stream()
            .filter(e -> e.type() == EventType.COMMIT)
            .toList();

    assertThat(commits)
        .extracting(RawEvent::id, RawEvent::ai)
        .containsExactlyInAnyOrder(tuple("commit:completion", true), tuple("commit:normal", false));
    // Descartado antes de recarregar a mensagem: o merge de teste truncado não custa requisição.
    assertThat(client.urls).noneMatch(u -> u.contains("/commits/merge"));
  }

  @Test
  void recognisesOnlyTheTestMergeMessage() {
    assertThat(PullRequestTestMerge.is("Merge pull request 123 from feat/x into main")).isTrue();
    assertThat(
            PullRequestTestMerge.is(
                "Merge pull request 7 from refs/heads/a into refs/heads/b\n\ncorpo"))
        .isTrue();
    assertThat(PullRequestTestMerge.is("Merged PR 123: nova régua")).isFalse();
    assertThat(PullRequestTestMerge.is("Merge branch 'main' into feat/x")).isFalse();
    assertThat(PullRequestTestMerge.is("fix: Merge pull request 1 from a into b")).isFalse();
    assertThat(PullRequestTestMerge.is(null)).isFalse();
  }

  @Test
  void productionRuleMatchesWithDivergentSpacesOnBothEnds() {
    assertThat(AdoMapper.matchesProduction("Deploy to PRD", "Deploy to   \n  PRD")).isTrue();
    assertThat(AdoMapper.matchesProduction("Deploy  to\tPRD ", "deploy to prd")).isTrue();
    assertThat(AdoMapper.matchesProduction("Deploy to HML", "Deploy to PRD")).isFalse();
    assertThat(AdoMapper.matchesProduction("Deploy  PRD", null)).isTrue();
    assertThat(AdoMapper.matchesProduction("Deploy HML", "  ")).isFalse();
  }

  @Test
  void readsBuildsInPagesWithoutRepeatingTheBoundaryBuild() {
    FakeStructure structure =
        new FakeStructure(List.of(new Repository("repoA", "orgX", "ProjP", "t:1", "Production")));
    PagingClient client = new PagingClient();
    AdoEventSource source = new AdoEventSource(client, new FakeConfig(), structure);

    List<RawEvent> deploys =
        source
            .fetchSince("tok", Instant.parse("2026-11-01T00:00:00Z"), (phase, s, c) -> {})
            .events()
            .stream()
            .filter(e -> e.type() == EventType.DEPLOY)
            .toList();

    // Uma página cheia (1000) e uma parcial que repete o build da fronteira: 1001 builds únicos.
    assertThat(client.buildPages).isEqualTo(2);
    assertThat(deploys).hasSize(1001);
  }

  private static JsonNode json(String s) {
    try {
      return JSON.readTree(s);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  private static final class CommitsClient implements AdoRestClient {
    final List<String> urls = new ArrayList<>();

    @Override
    public JsonNode get(String url, String token) {
      urls.add(url);
      if (url.contains("/commits?")) {
        return json(
            "{\"value\":["
                + "{\"commitId\":\"merge\",\"comment\":\"Merge pull request 123 from feat/x into"
                + " main\",\"commentTruncated\":true,"
                + "\"author\":{\"email\":\"ana@empresa.com\",\"date\":\"2026-12-02T10:00:00Z\"}},"
                + "{\"commitId\":\"completion\",\"comment\":\"Merged PR 123: nova régua\\n\\n"
                + "Co-authored-by: Copilot <copilot@github.com>\","
                + "\"author\":{\"email\":\"ana@empresa.com\",\"date\":\"2026-12-03T10:00:00Z\"}},"
                + "{\"commitId\":\"normal\",\"comment\":\"fix: ajuste\","
                + "\"author\":{\"email\":\"ana@empresa.com\",\"date\":\"2026-12-04T10:00:00Z\"}}"
                + "]}");
      }
      return json("{\"value\":[]}");
    }

    @Override
    public JsonNode post(String url, String token, String body) {
      return json("{\"workItems\":[]}");
    }
  }

  /** 1000 builds na primeira página; a segunda repete o último e traz mais um. */
  private static final class PagingClient implements AdoRestClient {
    int buildPages;

    @Override
    public JsonNode get(String url, String token) {
      if (url.contains("/timeline")) {
        return json(
            "{\"records\":[{\"id\":\"st\",\"type\":\"Stage\",\"name\":\"Production\","
                + "\"result\":\"succeeded\",\"finishTime\":\"2026-11-10T10:30:00Z\"}]}");
      }
      if (url.contains("/build/builds?")) {
        buildPages++;
        StringBuilder sb = new StringBuilder("{\"value\":[");
        if (buildPages == 1) {
          for (int i = 1; i <= 1000; i++) {
            sb.append(i > 1 ? "," : "").append(build(i, "2026-11-0" + (1 + i / 200)));
          }
        } else {
          sb.append(build(1000, "2026-11-06")).append(",").append(build(1001, "2026-11-07"));
        }
        return json(sb.append("]}").toString());
      }
      return json("{\"value\":[]}");
    }

    private static String build(int id, String day) {
      return "{\"id\":"
          + id
          + ",\"queueTime\":\""
          + day
          + "T09:00:00Z\",\"finishTime\":\""
          + day
          + "T10:00:00Z\",\"repository\":{\"name\":\"repoA\"}}";
    }

    @Override
    public JsonNode post(String url, String token, String body) {
      return json("{\"workItems\":[]}");
    }
  }
}
