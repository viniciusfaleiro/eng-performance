package com.engperf.adapter.outbound.ado;

import com.engperf.domain.config.ImpedimentConvention;
import com.engperf.domain.metrics.Interval;
import com.engperf.domain.metrics.Intervals;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The stretches of time a work item was impeded, and the reason the team gave for each.
 *
 * <p>The board this was built for has no blocked column: impediment is a <strong>Picklist
 * field</strong> being set, and the value chosen is the impediment's type. So the signal cannot
 * come from the state history alone — but it comes from the <em>same</em> payload. The update
 * history is already fetched once per work item for the state transitions, and it carries the
 * before/after of every field, which is why reading the signal costs no request of its own.
 *
 * <p>The field answers both questions at once: a value other than blank or "None" says
 * <em>that</em> the item stood still, and the value itself says <em>why</em>. An organisation may
 * have more than one such field (one per process), so the convention is a priority list: the item
 * is impeded while any of them is set, and the first one set names the reason. One reason at a time
 * is what keeps the reasons of an item from overlapping, so they always sum to its impeded time.
 */
final class ImpedimentTimeline {

  private static final Logger LOG = LoggerFactory.getLogger(ImpedimentTimeline.class);

  private static final ImpedimentTimeline EMPTY =
      new ImpedimentTimeline(List.of(), Map.of(), Map.of());

  private final List<Interval> blocked;
  private final Map<String, List<Interval>> byReason;
  private final Map<String, String> labels;

  private ImpedimentTimeline(
      List<Interval> blocked, Map<String, List<Interval>> byReason, Map<String, String> labels) {
    this.blocked = blocked;
    this.byReason = byReason;
    this.labels = labels;
  }

  static ImpedimentTimeline none() {
    return EMPTY;
  }

  /**
   * Reconstructs the timeline from the item's update history.
   *
   * <p>Every configured field is followed at once. The value of each field before its first
   * recorded change is taken from that change's {@code oldValue}, so an item impeded at creation is
   * impeded from the start of its history rather than from the moment someone happened to edit the
   * field. Between two changes the item is impeded while any field is set, and the stretch goes to
   * the first field of the list that is set — one reason at a time, so no hour is counted twice. A
   * value still in force on the last revision runs to {@code now} — the same open end the state
   * reconstruction gives the item's current state.
   */
  static ImpedimentTimeline of(
      String wiId,
      JsonNode updates,
      ImpedimentConvention convention,
      Instant changed,
      Instant now) {
    if (convention == null || !convention.enabled()) {
      return EMPTY;
    }
    List<String> fields = convention.fieldNames();
    List<Change> changes = changes(wiId, updates, fields, changed, now);
    if (changes.isEmpty()) {
      return EMPTY;
    }
    List<Interval> blockedRaw = new ArrayList<>();
    Map<String, List<Interval>> reasonRaw = new LinkedHashMap<>();
    Map<String, String> labels = new LinkedHashMap<>();

    String[] values = new String[fields.size()];
    for (int i = changes.size() - 1; i >= 0; i--) {
      Change c = changes.get(i);
      values[c.field()] = c.before(); // a primeira mudança de cada campo é a última a escrever
    }
    long cursor = changes.get(0).at();
    for (Change c : changes) {
      if (c.at() > cursor) {
        record(blockedRaw, reasonRaw, cursor, c.at(), reason(values, labels));
      }
      values[c.field()] = c.after();
      cursor = Math.max(cursor, c.at());
    }
    record(blockedRaw, reasonRaw, cursor, now.toEpochMilli(), reason(values, labels));

    if (blockedRaw.isEmpty()) {
      return EMPTY;
    }
    Map<String, List<Interval>> byReason = new LinkedHashMap<>();
    reasonRaw.forEach((r, raw) -> byReason.put(r, Intervals.union(raw)));
    // A troca direta de um valor para outro (Infra → Cliente) deixa os trechos encostados, e a
    // união os junta: o item seguiu impedido, só mudou o porquê.
    ImpedimentTimeline timeline =
        new ImpedimentTimeline(Intervals.union(blockedRaw), byReason, Map.copyOf(labels));
    LOG.debug(
        "WI {}: {} intervalo(s) impedido(s), motivos {}",
        wiId,
        timeline.blocked.size(),
        byReason.keySet());
    return timeline;
  }

  private static void record(
      List<Interval> blockedRaw,
      Map<String, List<Interval>> reasonRaw,
      long from,
      long to,
      String reason) {
    if (to <= from || reason == null) {
      return;
    }
    Interval interval = new Interval(from, to);
    blockedRaw.add(interval);
    reasonRaw.computeIfAbsent(reason, r -> new ArrayList<>()).add(interval);
  }

  boolean isEmpty() {
    return blocked.isEmpty();
  }

  /** How much of {@code [from, to)} the item spent impeded, in milliseconds. */
  long overlapMs(Instant from, Instant to) {
    return Intervals.overlapMs(blocked, from.toEpochMilli(), to.toEpochMilli());
  }

  /** The impeded stretches themselves, for the readings that subtract them from working time. */
  List<Interval> blocked() {
    return blocked;
  }

  /**
   * Impeded hours by reason inside {@code windows} — the stretches of the item's life the flow
   * actually counted. Clipping to them is what keeps the breakdown from claiming more than the
   * waiting figure it explains: time impeded in the backlog, before any work started, is in
   * neither.
   *
   * <p>No division among reasons is needed: only one reason is in force at a time, so the stretches
   * of different reasons never overlap and their hours add up to the impeded time inside the
   * windows.
   */
  Map<String, Double> hoursByReason(List<Interval> windows) {
    if (blocked.isEmpty() || windows.isEmpty()) {
      return Map.of();
    }
    Map<String, Double> out = new LinkedHashMap<>();
    byReason.forEach(
        (reason, intervals) -> {
          double h = hours(Intervals.union(clipAll(intervals, windows)));
          if (h > 0) {
            out.put(reason, h);
          }
        });
    return out;
  }

  /** The spelling the board used for a reason, for the legend. */
  String label(String reason) {
    return labels.getOrDefault(reason, reason);
  }

  private static List<Interval> clipAll(List<Interval> intervals, List<Interval> windows) {
    List<Interval> out = new ArrayList<>();
    for (Interval w : windows) {
      out.addAll(Intervals.clip(intervals, w.start(), w.end()));
    }
    return out;
  }

  private static double hours(List<Interval> intervals) {
    double total = 0;
    for (Interval i : intervals) {
      total += i.hours();
    }
    return total;
  }

  // ---- reading the update history ----

  /** One change to a configured field: which field, and its value before and after. */
  private record Change(long at, int field, String before, String after) {}

  private static List<Change> changes(
      String wiId, JsonNode updates, List<String> fields, Instant changed, Instant now) {
    // O reference name chega com a caixa que o processo do ADO deu ao campo; quem configura nem
    // sempre a acerta, e dois campos reais nunca diferem só por ela.
    Map<String, Integer> index = new HashMap<>();
    for (int i = fields.size() - 1; i >= 0; i--) {
      index.put(fields.get(i).toLowerCase(Locale.ROOT), i);
    }
    List<Change> out = new ArrayList<>();
    for (JsonNode u : updates.path("value")) {
      List<Change> here = new ArrayList<>();
      u.path("fields")
          .fields()
          .forEachRemaining(
              e -> {
                Integer i = index.get(e.getKey().toLowerCase(Locale.ROOT));
                if (i != null && !e.getValue().isNull()) {
                  here.add(
                      new Change(
                          0L,
                          i,
                          e.getValue().path("oldValue").asText(""),
                          e.getValue().path("newValue").asText("")));
                }
              });
      if (here.isEmpty()) {
        continue;
      }
      Instant at = RevisionDates.of(u, changed, now);
      if (at == null) {
        LOG.debug(
            "WI {}: revisão sem data utilizável ({}) — mudança de impedimento descartada",
            wiId,
            u.path("revisedDate").asText(""));
        continue;
      }
      here.forEach(c -> out.add(new Change(at.toEpochMilli(), c.field(), c.before(), c.after())));
    }
    out.sort(Comparator.comparingLong(Change::at));
    return out;
  }

  /**
   * The reason in force for the fields' current values: the first field of the list that is set, or
   * {@code null} when none is and the item is not impeded. The first spelling seen of each reason
   * is kept as its label.
   */
  private static String reason(String[] values, Map<String, String> labels) {
    for (String value : values) {
      if (set(value)) {
        String label = value.strip();
        String key = normalise(label);
        labels.putIfAbsent(key, label);
        return key;
      }
    }
    return null;
  }

  /** Whether the field's value means "impeded" — anything but blank and the board's "None". */
  static boolean set(String value) {
    String v = value == null ? "" : value.strip();
    return !v.isEmpty() && !"none".equals(v.toLowerCase(Locale.ROOT));
  }

  /**
   * The reason's stable key: case and spacing ignored, and the three characters that would make it
   * ambiguous as a detail key or collide with the reading's reserved "no reason" bucket replaced.
   */
  static String normalise(String label) {
    return label.strip().toLowerCase(Locale.ROOT).replaceAll("[,:?]", "-");
  }
}
