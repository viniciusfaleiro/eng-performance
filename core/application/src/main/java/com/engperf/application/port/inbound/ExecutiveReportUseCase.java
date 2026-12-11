package com.engperf.application.port.inbound;

import com.engperf.application.metrics.ExecutiveReport;
import com.engperf.domain.metrics.ContainerFilter;
import com.engperf.domain.metrics.Period;
import com.engperf.domain.metrics.WorkTypeFilter;

/**
 * Inbound port: the tiers and page badges of the executive report (Fluxo, DORA, IA) for a node in a
 * period. The selection applies as it does on the dashboards — Fluxo and IA honour the work-type
 * and container filters, DORA does not (a deploy carries several types at once).
 */
public interface ExecutiveReportUseCase {

  default ExecutiveReport report(String nodeId, Period period) {
    return report(nodeId, period, WorkTypeFilter.none(), ContainerFilter.none());
  }

  ExecutiveReport report(
      String nodeId, Period period, WorkTypeFilter workTypes, ContainerFilter containers);
}
