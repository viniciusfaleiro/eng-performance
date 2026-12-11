package com.engperf.adapter.inbound.web.metrics;

import com.engperf.adapter.inbound.web.auth.AuthWeb;
import com.engperf.adapter.inbound.web.auth.ForbiddenException;
import com.engperf.adapter.inbound.web.metrics.ReportDtos.ExecutiveReportDto;
import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.port.inbound.ExecutiveReportUseCase;
import com.engperf.application.port.inbound.PeriodResolverUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The classification behind the executive report: tiers per metric and one badge per page (Fluxo,
 * DORA, IA) for the selected node and period. The node is checked against the caller's access scope
 * exactly as on the dashboards (403 outside scope), and the payload is the node's aggregate — it
 * carries no child rows and no per-person data.
 */
@RestController
public class ExecutiveReportController {

  private final ExecutiveReportUseCase reports;
  private final PeriodResolverUseCase periods;

  public ExecutiveReportController(ExecutiveReportUseCase reports, PeriodResolverUseCase periods) {
    this.reports = reports;
    this.periods = periods;
  }

  @GetMapping("/api/reports/executive")
  public ExecutiveReportDto report(
      @RequestParam(defaultValue = "all") String node,
      PeriodQuery selection,
      WorkTypeQuery workTypes,
      ContainerQuery containers,
      @RequestAttribute(AuthWeb.USER) AuthenticatedUser user) {
    if (!user.scope().canView(node)) {
      throw new ForbiddenException("node outside access scope: " + node);
    }
    // O relatório é do agregado de um time, de uma vertical ou da organização: não há versão por
    // pessoa, e recusar aqui é o que garante isso para qualquer cliente, não só para a tela.
    if (node.startsWith("p:")) {
      throw new IllegalArgumentException("the executive report is not available for a person");
    }
    return ExecutiveReportDto.from(
        reports.report(
            node, periods.resolve(selection.toRequest()), workTypes.filter(), containers.filter()));
  }
}
