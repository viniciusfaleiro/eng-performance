package com.engperf.adapter.inbound.web.admin;

import com.engperf.adapter.inbound.web.admin.StructureDtos.CreateRepositoryRequest;
import com.engperf.adapter.inbound.web.admin.StructureDtos.MapRepositoryRequest;
import com.engperf.adapter.inbound.web.auth.AuthWeb;
import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.port.inbound.AdminAuditUseCase;
import com.engperf.application.port.inbound.AdminAuditUseCase.Target;
import com.engperf.application.port.inbound.RepositoryUseCase;
import com.engperf.domain.structure.Repository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Inbound REST adapter for repositories: register them one by one (org/project/key + team +
 * production stage), re-map to a team, and delete. 1 repo → 1 team.
 */
@RestController
public class RepositoryController {

  private final RepositoryUseCase repositories;
  private final AdminAuditUseCase audit;

  public RepositoryController(RepositoryUseCase repositories, AdminAuditUseCase audit) {
    this.repositories = repositories;
    this.audit = audit;
  }

  @GetMapping("/api/admin/repositories")
  public List<Repository> repositories() {
    return repositories.repositories();
  }

  @PostMapping("/api/admin/repositories")
  @ResponseStatus(HttpStatus.CREATED)
  public Repository register(
      @RequestBody CreateRepositoryRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    Repository saved =
        repositories.register(
            request.key(),
            request.organization(),
            request.project(),
            request.teamId(),
            request.productionStage());
    audit.record(Actors.of(user), "repository.register", target(saved), team(saved));
    return saved;
  }

  @PutMapping("/api/admin/repositories/{key}/team")
  public Repository mapToTeam(
      @PathVariable String key,
      @RequestBody MapRepositoryRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    Repository saved = repositories.mapToTeam(key, request.teamId());
    audit.record(Actors.of(user), "repository.map", target(saved), team(saved));
    return saved;
  }

  @DeleteMapping("/api/admin/repositories/{key}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @PathVariable String key,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    Repository removed =
        repositories.repositories().stream()
            .filter(r -> r.key().equals(key))
            .findFirst()
            .orElse(null);
    repositories.delete(key);
    if (removed != null) {
      audit.record(Actors.of(user), "repository.remove", target(removed), team(removed));
    }
  }

  private static Target target(Repository repository) {
    return new Target("repository", repository.key(), repository.key());
  }

  private static String team(Repository repository) {
    return repository.teamId() == null ? "Sem time" : "Time " + repository.teamId();
  }
}
