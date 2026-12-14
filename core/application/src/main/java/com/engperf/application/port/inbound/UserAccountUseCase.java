package com.engperf.application.port.inbound;

import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.account.Role;
import com.engperf.domain.account.UserAccount;
import java.util.List;

/** Inbound port: admin management of platform login accounts (not login/RBAC, which is S2). */
public interface UserAccountUseCase {

  List<UserAccount> accounts();

  UserAccount create(
      String name,
      String email,
      String rawPassword,
      Role role,
      AccountStatus status,
      String personId);

  /**
   * Updates an account on behalf of {@code actingAccountId}. Refused when it would take the Admin
   * profile or the active status away from the acting account itself or from the last active
   * administrator — either would lock everyone out of the configuration.
   */
  UserAccount update(
      String actingAccountId,
      String id,
      String name,
      Role role,
      AccountStatus status,
      String personId);

  /** Deletes an account; refused for the acting account and for the last active administrator. */
  void delete(String actingAccountId, String id);

  void resetPassword(String id, String rawPassword);
}
