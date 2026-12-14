package com.engperf.adapter.inbound.web.admin;

import com.engperf.adapter.inbound.web.admin.AccountDtos.CreateUserRequest;
import com.engperf.adapter.inbound.web.admin.AccountDtos.PasswordRequest;
import com.engperf.adapter.inbound.web.admin.AccountDtos.UpdateUserRequest;
import com.engperf.adapter.inbound.web.admin.AccountDtos.UserView;
import com.engperf.adapter.inbound.web.auth.AuthWeb;
import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.port.inbound.AdminAuditUseCase;
import com.engperf.application.port.inbound.AdminAuditUseCase.Target;
import com.engperf.application.port.inbound.UserAccountUseCase;
import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.account.Role;
import com.engperf.domain.account.UserAccount;
import java.util.List;
import java.util.Locale;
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

/** Inbound REST adapter for admin management of login accounts. */
@RestController
public class UserController {

  private final UserAccountUseCase users;
  private final AdminAuditUseCase audit;

  public UserController(UserAccountUseCase users, AdminAuditUseCase audit) {
    this.users = users;
    this.audit = audit;
  }

  @GetMapping("/api/admin/users")
  public List<UserView> list() {
    return users.accounts().stream().map(UserView::from).toList();
  }

  @PostMapping("/api/admin/users")
  @ResponseStatus(HttpStatus.CREATED)
  public UserView create(
      @RequestBody CreateUserRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    UserAccount created =
        users.create(
            request.name(),
            request.email(),
            request.password(),
            role(request.role()),
            status(request.status()),
            request.personId());
    audit.record(Actors.of(user), "account.create", target(created), profile(created));
    return UserView.from(created);
  }

  @PutMapping("/api/admin/users/{id}")
  public UserView update(
      @PathVariable String id,
      @RequestBody UpdateUserRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    AccountStatus before =
        users.accounts().stream()
            .filter(a -> a.id().equals(id))
            .map(UserAccount::status)
            .findFirst()
            .orElse(null);
    UserAccount saved =
        users.update(
            Actors.idOf(user),
            id,
            request.name(),
            role(request.role()),
            status(request.status()),
            request.personId());
    audit.record(Actors.of(user), action(before, saved.status()), target(saved), profile(saved));
    return UserView.from(saved);
  }

  @DeleteMapping("/api/admin/users/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @PathVariable String id,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    UserAccount removed =
        users.accounts().stream().filter(a -> a.id().equals(id)).findFirst().orElse(null);
    users.delete(Actors.idOf(user), id);
    if (removed != null) {
      audit.record(Actors.of(user), "account.delete", target(removed), profile(removed));
    }
  }

  @PutMapping("/api/admin/users/{id}/password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void resetPassword(
      @PathVariable String id,
      @RequestBody PasswordRequest request,
      @RequestAttribute(name = AuthWeb.USER, required = false) AuthenticatedUser user) {
    users.resetPassword(id, request.newPassword());
    audit.record(Actors.of(user), "account.password", new Target("account", id, id), "");
  }

  private static Target target(UserAccount account) {
    return new Target("account", account.id(), account.email());
  }

  private static String profile(UserAccount account) {
    return "Perfil " + account.role().name().toLowerCase(Locale.ROOT);
  }

  /** Disabling and re-enabling are named in the record; any other edit is a plain update. */
  private static String action(AccountStatus before, AccountStatus after) {
    if (before != after && after == AccountStatus.DISABLED) {
      return "account.disable";
    }
    if (before == AccountStatus.DISABLED && after != AccountStatus.DISABLED) {
      return "account.enable";
    }
    return "account.update";
  }

  private static Role role(String value) {
    return value == null ? null : parse(Role.class, value, "role");
  }

  private static AccountStatus status(String value) {
    return value == null ? null : parse(AccountStatus.class, value, "status");
  }

  private static <E extends Enum<E>> E parse(Class<E> type, String value, String field) {
    try {
      return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException("invalid " + field + ": " + value);
    }
  }
}
