package com.engperf.adapter.inbound.web.admin;

import com.engperf.application.port.inbound.AdminImpactUseCase;
import com.engperf.application.port.inbound.AdminImpactUseCase.PersonImpact;
import com.engperf.application.port.inbound.AdminImpactUseCase.RepositoryImpact;
import com.engperf.application.port.inbound.AdminImpactUseCase.TeamImpact;
import com.engperf.application.port.inbound.AdminImpactUseCase.VerticalImpact;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Inbound REST adapter for the preview of a removal: what is about to change, counted on the real
 * data, before the admin confirms. Read-only.
 */
@RestController
public class ImpactController {

  private final AdminImpactUseCase impact;

  public ImpactController(AdminImpactUseCase impact) {
    this.impact = impact;
  }

  @GetMapping("/api/admin/impact/people/{id}")
  public PersonImpact person(
      @PathVariable String id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return impact.person(id, date);
  }

  @GetMapping("/api/admin/impact/teams/{id}")
  public TeamImpact team(
      @PathVariable String id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return impact.team(id, date);
  }

  @GetMapping("/api/admin/impact/verticals/{id}")
  public VerticalImpact vertical(@PathVariable String id) {
    return impact.vertical(id);
  }

  @GetMapping("/api/admin/impact/repositories/{key}")
  public RepositoryImpact repository(@PathVariable String key) {
    return impact.repository(key);
  }
}
