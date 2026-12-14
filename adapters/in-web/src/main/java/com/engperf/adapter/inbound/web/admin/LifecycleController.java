package com.engperf.adapter.inbound.web.admin;

import com.engperf.adapter.inbound.web.admin.LifecycleDtos.ArchiveTeamRequest;
import com.engperf.adapter.inbound.web.admin.LifecycleDtos.ArchiveVerticalRequest;
import com.engperf.adapter.inbound.web.admin.LifecycleDtos.AuditView;
import com.engperf.adapter.inbound.web.admin.LifecycleDtos.DeactivateRequest;
import com.engperf.adapter.inbound.web.admin.LifecycleDtos.LeaveTeamRequest;
import com.engperf.adapter.inbound.web.admin.LifecycleDtos.MoveRequest;
import com.engperf.adapter.inbound.web.admin.LifecycleDtos.ReactivateRequest;
import com.engperf.adapter.inbound.web.admin.LifecycleDtos.RenameRequest;
import com.engperf.adapter.inbound.web.auth.AuthWeb;
import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.port.inbound.AdminAuditUseCase;
import com.engperf.application.port.inbound.NodeLifecycleUseCase;
import com.engperf.application.port.inbound.NodeLifecycleUseCase.ArchivePlan;
import com.engperf.application.port.inbound.PersonLifecycleUseCase;
import com.engperf.application.port.inbound.PersonLifecycleUseCase.ManagerChange;
import com.engperf.domain.audit.AuditEntry;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Inbound REST adapter for taking people, teams and verticals out of the structure, and for the
 * record of admin changes. Every change answers with its record, so the screen can offer the
 * immediate undo.
 */
@RestController
public class LifecycleController {

  private final PersonLifecycleUseCase people;
  private final NodeLifecycleUseCase nodes;
  private final AdminAuditUseCase audit;

  public LifecycleController(
      PersonLifecycleUseCase people, NodeLifecycleUseCase nodes, AdminAuditUseCase audit) {
    this.people = people;
    this.nodes = nodes;
    this.audit = audit;
  }

  @PostMapping("/api/admin/people/{id}/leave-team")
  public AuditView leaveTeam(
      @PathVariable String id,
      @RequestBody LeaveTeamRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(
        people.leaveTeam(
            Actors.of(user),
            id,
            request.lastDay(),
            new ManagerChange(request.changeManager(), request.newManagerId())));
  }

  @PostMapping("/api/admin/people/{id}/team-change")
  public AuditView teamChange(
      @PathVariable String id,
      @RequestBody MoveRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(
        people.move(
            Actors.of(user),
            id,
            request.teamId(),
            request.effectiveDate(),
            new ManagerChange(request.changeManager(), request.newManagerId())));
  }

  @PostMapping("/api/admin/people/{id}/deactivate")
  public AuditView deactivate(
      @PathVariable String id,
      @RequestBody DeactivateRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    // Disabling the account is the default: someone who left should not keep a login by omission.
    boolean disableAccount = request.disableAccount() == null || request.disableAccount();
    return view(
        people.deactivate(
            Actors.of(user), id, request.lastDay(), disableAccount, request.managerReplacements()));
  }

  @PostMapping("/api/admin/people/{id}/reactivate")
  public AuditView reactivate(
      @PathVariable String id,
      @RequestBody ReactivateRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(people.reactivate(Actors.of(user), id, request.teamId(), request.effectiveDate()));
  }

  @DeleteMapping("/api/admin/people/{id}")
  public AuditView deletePerson(
      @PathVariable String id,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(people.delete(Actors.of(user), id));
  }

  @PutMapping("/api/admin/teams/{id}")
  public AuditView renameTeam(
      @PathVariable String id,
      @RequestBody RenameRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(nodes.renameTeam(Actors.of(user), id, request.name()));
  }

  @PostMapping("/api/admin/teams/{id}/archive")
  public AuditView archiveTeam(
      @PathVariable String id,
      @RequestBody ArchiveTeamRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(
        nodes.archiveTeam(
            Actors.of(user),
            id,
            request.lastDay(),
            new ArchivePlan(request.movePeopleToTeamId(), request.moveRepositoriesToTeamId())));
  }

  @PostMapping("/api/admin/teams/{id}/restore")
  public AuditView restoreTeam(
      @PathVariable String id,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(nodes.restoreTeam(Actors.of(user), id));
  }

  @PutMapping("/api/admin/verticals/{id}")
  public AuditView renameVertical(
      @PathVariable String id,
      @RequestBody RenameRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(nodes.renameVertical(Actors.of(user), id, request.name()));
  }

  @PostMapping("/api/admin/verticals/{id}/archive")
  public AuditView archiveVertical(
      @PathVariable String id,
      @RequestBody ArchiveVerticalRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(nodes.archiveVertical(Actors.of(user), id, request.lastDay()));
  }

  @PostMapping("/api/admin/verticals/{id}/restore")
  public AuditView restoreVertical(
      @PathVariable String id,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(nodes.restoreVertical(Actors.of(user), id));
  }

  @GetMapping("/api/admin/audit")
  public List<AuditView> recent() {
    return audit.recent().stream().map(this::view).toList();
  }

  @PostMapping("/api/admin/audit/{id}/undo")
  public AuditView undo(
      @PathVariable String id,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    return view(audit.undo(Actors.of(user), id));
  }

  private AuditView view(AuditEntry entry) {
    return AuditView.from(entry, audit.undoable(entry));
  }
}
