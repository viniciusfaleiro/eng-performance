package com.engperf.adapter.inbound.web.admin;

import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.port.inbound.AdminAuditUseCase.Actor;

/** Turns the authenticated caller into the actor recorded with an admin change. */
final class Actors {

  private Actors() {}

  static Actor of(AuthenticatedUser user) {
    return user == null
        ? new Actor(null, "")
        : new Actor(user.account().id(), user.account().name());
  }

  static String idOf(AuthenticatedUser user) {
    return user == null ? null : user.account().id();
  }
}
