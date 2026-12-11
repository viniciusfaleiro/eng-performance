package com.engperf.application.metrics;

import com.engperf.domain.metrics.EventType;
import java.time.Instant;
import java.util.Map;

/**
 * One raw event considered by a metric's aggregation for a node in a period — the troubleshooting
 * unit: a link back to the Azure DevOps record, the entity it was attributed to, and the measure it
 * contributed. {@code counted} mirrors exactly whether {@link MetricsEngine#items} included it in
 * the aggregated value; when {@code false}, {@code excludedReason} says why (e.g. no measure, or
 * superseded by a more recent event of the same entity in a {@code SNAPSHOT} metric).
 *
 * <p>{@code impededHours} carries the item's impeded hours by reason (the normalised reason key, as
 * the waiting breakdown names its slices), empty when the item was never impeded. It is what lets
 * the waiting drawer narrow the items to the ones a reason was made of.
 */
public record MetricDrilldownItem(
    String eventId,
    EventType eventType,
    String url,
    String label,
    String entity,
    Instant occurredAt,
    double measure,
    boolean counted,
    String excludedReason,
    Map<String, Double> impededHours) {

  public MetricDrilldownItem {
    impededHours = Map.copyOf(impededHours);
  }
}
