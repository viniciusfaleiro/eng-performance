package com.engperf.adapter.inbound.web.admin;

import com.engperf.adapter.inbound.web.admin.StructureDtos.CreatePersonRequest;
import com.engperf.adapter.inbound.web.admin.StructureDtos.CreateTeamRequest;
import com.engperf.adapter.inbound.web.admin.StructureDtos.CreateVerticalRequest;
import com.engperf.adapter.inbound.web.admin.StructureDtos.ManagerRequest;
import com.engperf.adapter.inbound.web.admin.StructureDtos.PersonResponse;
import com.engperf.adapter.inbound.web.auth.AuthWeb;
import com.engperf.adapter.inbound.web.auth.ForbiddenException;
import com.engperf.adapter.inbound.web.auth.ScopeViews;
import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.port.inbound.AdminAuditUseCase;
import com.engperf.application.port.inbound.AdminAuditUseCase.Target;
import com.engperf.application.port.inbound.StructureUseCase;
import com.engperf.application.structure.TreeNode;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Inbound REST adapter for the organization structure and its admin CRUD. */
@RestController
public class StructureController {

  private final StructureUseCase structure;
  private final AdminAuditUseCase audit;

  public StructureController(StructureUseCase structure, AdminAuditUseCase audit) {
    this.structure = structure;
    this.audit = audit;
  }

  @GetMapping("/api/structure/tree")
  public TreeNode tree(@RequestAttribute(AuthWeb.USER) AuthenticatedUser user) {
    return ScopeViews.prune(structure.tree(), user.scope());
  }

  /**
   * Returns a single structure node, enforcing coaching-only visibility: 403 when the node is
   * outside the caller's scope (a team they don't manage, or a peer's individual view). This is the
   * seam the S3+ dashboards hang their metrics off of.
   */
  @GetMapping("/api/structure/nodes/{nodeId}")
  public TreeNode node(
      @PathVariable String nodeId, @RequestAttribute(AuthWeb.USER) AuthenticatedUser user) {
    if (!user.scope().canView(nodeId)) {
      throw new ForbiddenException("node outside access scope: " + nodeId);
    }
    return find(structure.tree(), nodeId)
        .orElseThrow(() -> new java.util.NoSuchElementException("node not found: " + nodeId));
  }

  private static java.util.Optional<TreeNode> find(TreeNode node, String id) {
    if (node.id().equals(id)) {
      return java.util.Optional.of(node);
    }
    for (TreeNode child : node.children()) {
      java.util.Optional<TreeNode> hit = find(child, id);
      if (hit.isPresent()) {
        return hit;
      }
    }
    return java.util.Optional.empty();
  }

  @GetMapping("/api/admin/verticals")
  public List<Vertical> verticals() {
    return structure.verticals();
  }

  @PostMapping("/api/admin/verticals")
  @ResponseStatus(HttpStatus.CREATED)
  public Vertical createVertical(
      @RequestBody CreateVerticalRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    Vertical created = structure.createVertical(request.name(), request.managerId());
    audit.record(
        Actors.of(user),
        "vertical.create",
        new Target("vertical", created.id(), created.name()),
        "");
    return created;
  }

  @PutMapping("/api/admin/verticals/{id}/manager")
  public Vertical setVerticalManager(
      @PathVariable String id,
      @RequestBody ManagerRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    String before = managerOf(structure.verticals(), id);
    Vertical saved = structure.setVerticalManager(id, request.managerId());
    audit.record(
        Actors.of(user),
        "vertical.manager",
        new Target("vertical", saved.id(), saved.name()),
        personName(before) + " → " + personName(saved.managerId()));
    return saved;
  }

  @GetMapping("/api/admin/teams")
  public List<Team> teams() {
    return structure.teams();
  }

  @PostMapping("/api/admin/teams")
  @ResponseStatus(HttpStatus.CREATED)
  public Team createTeam(
      @RequestBody CreateTeamRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    Team created = structure.createTeam(request.name(), request.verticalId(), request.managerId());
    audit.record(
        Actors.of(user), "team.create", new Target("team", created.id(), created.name()), "");
    return created;
  }

  @PutMapping("/api/admin/teams/{id}/manager")
  public Team setTeamManager(
      @PathVariable String id,
      @RequestBody ManagerRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    String before =
        structure.teams().stream()
            .filter(t -> t.id().equals(id))
            .findFirst()
            .map(Team::managerId)
            .orElse(null);
    Team saved = structure.setTeamManager(id, request.managerId());
    audit.record(
        Actors.of(user),
        "team.manager",
        new Target("team", saved.id(), saved.name()),
        personName(before) + " → " + personName(saved.managerId()));
    return saved;
  }

  private static String managerOf(List<Vertical> verticals, String id) {
    return verticals.stream()
        .filter(v -> v.id().equals(id))
        .findFirst()
        .map(Vertical::managerId)
        .orElse(null);
  }

  private String personName(String personId) {
    if (personId == null) {
      return "sem gestor";
    }
    return structure.people().stream()
        .filter(p -> p.id().equals(personId))
        .map(com.engperf.domain.structure.Person::name)
        .findFirst()
        .orElse(personId);
  }

  @GetMapping("/api/admin/people")
  public List<PersonResponse> people() {
    return structure.people().stream().map(PersonResponse::from).toList();
  }

  @PostMapping("/api/admin/people")
  @ResponseStatus(HttpStatus.CREATED)
  public PersonResponse createPerson(
      @RequestBody CreatePersonRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    LocalDate effective =
        request.effectiveDate() == null ? LocalDate.now() : request.effectiveDate();
    com.engperf.domain.structure.Person created =
        structure.createPerson(request.name(), request.email(), request.teamId(), effective);
    audit.record(
        Actors.of(user), "person.create", new Target("person", created.id(), created.name()), "");
    return PersonResponse.from(created);
  }
}
