package com.engperf.adapter.outbound.ado;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A project's pipeline runs since the mark, read in pages (the list is capped per call). */
final class BuildPages {

  private BuildPages() {}

  /**
   * Every build that finished since the mark. The list is capped per call, so it is read in pages
   * ordered by finish time, each starting at the last finish seen; the build on the boundary comes
   * back twice and is kept once. One extra request per {@value #BUILD_PAGE} builds.
   */
  static List<JsonNode> read(
      AdoRestClient client, String org, String proj, String sinceIso, String token) {
    List<JsonNode> all = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    String from = sinceIso;
    while (true) {
      List<JsonNode> page = new ArrayList<>();
      AdoEventSource.arr(
              client.get(
                  org
                      + "/"
                      + proj
                      + "/_apis/build/builds?minTime="
                      + URLEncoder.encode(from, StandardCharsets.UTF_8).replace("+", "%20")
                      + "&queryOrder=finishTimeAscending&$top="
                      + BUILD_PAGE
                      + "&"
                      + AdoEventSource.API,
                  token))
          .forEach(page::add);
      int added = 0;
      String last = from;
      for (JsonNode run : page) {
        if (seen.add(run.path("id").asText())) {
          all.add(run);
          added++;
        }
        last = run.path("finishTime").asText(last);
      }
      if (page.size() < BUILD_PAGE || added == 0 || last.equals(from)) {
        return all;
      }
      from = last;
    }
  }

  private static final int BUILD_PAGE = 1000;
}
