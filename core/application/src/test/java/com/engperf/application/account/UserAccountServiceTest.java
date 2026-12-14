package com.engperf.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.engperf.application.port.inbound.IdentityUseCase;
import com.engperf.application.port.outbound.PasswordHasher;
import com.engperf.application.port.outbound.UserAccountRepositoryPort;
import com.engperf.application.structure.Coverage;
import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.account.Role;
import com.engperf.domain.account.UserAccount;
import com.engperf.domain.common.ConflictException;
import com.engperf.domain.structure.CommitterIdentity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserAccountServiceTest {

  private FakeRepo repo;
  private UserAccountService service;

  @BeforeEach
  void setUp() {
    repo = new FakeRepo();
    service = new UserAccountService(repo, HASHER, NOOP_IDENTITIES);
  }

  private static final IdentityUseCase NOOP_IDENTITIES =
      new IdentityUseCase() {
        @Override
        public List<CommitterIdentity> identities() {
          return List.of();
        }

        @Override
        public CommitterIdentity assign(String identity, String personId) {
          return null;
        }

        @Override
        public Coverage coverage() {
          return Coverage.of(0, 0);
        }

        @Override
        public Reload reload() {
          return new Reload(0, 0);
        }

        @Override
        public int autoLink() {
          return 0;
        }
      };

  private static final PasswordHasher HASHER =
      new PasswordHasher() {
        @Override
        public String hash(String raw) {
          return "h:" + raw;
        }

        @Override
        public boolean matches(String raw, String hash) {
          return hash != null && hash.equals("h:" + raw);
        }
      };

  @Test
  void createsHashesAndDerivesId() {
    UserAccount a =
        service.create("Ana", "Ana@Empresa.com", "secret123", Role.MANAGER, null, "p:ana");
    assertThat(a.id()).isEqualTo("u:ana-empresa-com");
    assertThat(a.email()).isEqualTo("ana@empresa.com");
    assertThat(a.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(a.passwordHash()).isEqualTo("h:secret123");
  }

  @Test
  void rejectsDuplicateEmailAndBlankPassword() {
    service.create("Ana", "ana@x.com", "pw12345678", Role.ADMIN, AccountStatus.ACTIVE, null);
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () ->
                service.create("Ana2", "ana@x.com", "pw2", Role.ADMIN, AccountStatus.ACTIVE, null));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> service.create("B", "b@x.com", " ", Role.ADMIN, AccountStatus.ACTIVE, null));
  }

  @Test
  void updatesResetsAndDeletes() {
    UserAccount a =
        service.create(
            "Ana", "ana@x.com", "pw12345678", Role.CONTRIBUTOR, AccountStatus.ACTIVE, null);
    UserAccount updated =
        service.update("u:root", a.id(), "Ana S.", Role.MANAGER, AccountStatus.DISABLED, "p:ana");
    assertThat(updated.role()).isEqualTo(Role.MANAGER);
    assertThat(updated.status()).isEqualTo(AccountStatus.DISABLED);

    service.resetPassword(a.id(), "newpass99");
    assertThat(repo.findById(a.id()))
        .get()
        .extracting(UserAccount::passwordHash)
        .isEqualTo("h:newpass99");

    service.delete("u:root", a.id());
    assertThat(repo.findAll()).isEmpty();
  }

  @Test
  void anAdminCannotDeleteOrDemoteTheirOwnAccount() {
    UserAccount me = admin("Me", "me@x.com");
    admin("Other", "other@x.com");

    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.delete(me.id(), me.id()));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () -> service.update(me.id(), me.id(), null, Role.EXEC, AccountStatus.ACTIVE, null));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () -> service.update(me.id(), me.id(), null, Role.ADMIN, AccountStatus.DISABLED, null));
    // Editing anything else on the own account is still fine.
    assertThat(service.update(me.id(), me.id(), "Me Too", null, null, null).name())
        .isEqualTo("Me Too");
  }

  @Test
  void theLastActiveAdministratorCannotBeRemovedOrDisabled() {
    UserAccount only = admin("Only", "only@x.com");
    UserAccount disabledAdmin =
        service.create("Old", "old@x.com", "pw12345678", Role.ADMIN, AccountStatus.DISABLED, null);

    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(() -> service.delete("u:someone", only.id()));
    assertThatExceptionOfType(ConflictException.class)
        .isThrownBy(
            () ->
                service.update(
                    "u:someone", only.id(), null, Role.ADMIN, AccountStatus.DISABLED, null));
    // A disabled admin is not what keeps the configuration reachable: it can go.
    service.delete("u:someone", disabledAdmin.id());

    UserAccount second = admin("Second", "second@x.com");
    service.delete(second.id(), only.id());
    assertThat(repo.findAll()).extracting(UserAccount::id).containsExactly(second.id());
  }

  @Test
  void deletingAnUnknownAccountIsNotFound() {
    assertThatExceptionOfType(java.util.NoSuchElementException.class)
        .isThrownBy(() -> service.delete("u:root", "u:nobody"));
  }

  private UserAccount admin(String name, String email) {
    return service.create(name, email, "pw12345678", Role.ADMIN, AccountStatus.ACTIVE, null);
  }

  private static final class FakeRepo implements UserAccountRepositoryPort {
    private final Map<String, UserAccount> byId = new LinkedHashMap<>();

    @Override
    public UserAccount save(UserAccount account) {
      byId.put(account.id(), account);
      return account;
    }

    @Override
    public List<UserAccount> findAll() {
      return new ArrayList<>(byId.values());
    }

    @Override
    public Optional<UserAccount> findById(String id) {
      return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
      return byId.values().stream().filter(a -> a.email().equals(email)).findFirst();
    }

    @Override
    public void deleteById(String id) {
      byId.remove(id);
    }
  }
}
