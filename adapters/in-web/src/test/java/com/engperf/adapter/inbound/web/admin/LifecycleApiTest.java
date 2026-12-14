package com.engperf.adapter.inbound.web.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.engperf.adapter.inbound.web.admin.LifecycleFakes.Accounts;
import com.engperf.adapter.inbound.web.admin.LifecycleFakes.Audit;
import com.engperf.adapter.inbound.web.admin.LifecycleFakes.Structure;
import com.engperf.adapter.inbound.web.auth.AuthWeb;
import com.engperf.application.audit.AuditTrail;
import com.engperf.application.auth.AuthenticatedUser;
import com.engperf.application.port.outbound.EventStorePort;
import com.engperf.application.structure.AdminImpactService;
import com.engperf.application.structure.NodeLifecycleService;
import com.engperf.application.structure.PersonLifecycleService;
import com.engperf.domain.access.AccessScope;
import com.engperf.domain.account.AccountStatus;
import com.engperf.domain.account.Role;
import com.engperf.domain.account.UserAccount;
import com.engperf.domain.metrics.EventType;
import com.engperf.domain.metrics.RawEvent;
import com.engperf.domain.structure.CommitterIdentity;
import com.engperf.domain.structure.Person;
import com.engperf.domain.structure.Repository;
import com.engperf.domain.structure.Team;
import com.engperf.domain.structure.Vertical;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** The removal, archive, impact and audit endpoints, over the real services and in-memory ports. */
class LifecycleApiTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate JAN1 = LocalDate.of(2026, 1, 1);

  private final Structure structure = new Structure();
  private final Accounts accounts = new Accounts();
  private final Audit auditLog = new Audit();
  private final List<RawEvent> events = new ArrayList<>();
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    structure.saveVertical(new Vertical("v:pag", "Pagamentos", null));
    structure.saveTeam(new Team("t:checkout", "Checkout", "v:pag", "p:ana", null));
    structure.saveTeam(new Team("t:antifraude", "Antifraude", "v:pag", null, null));
    structure.savePerson(Person.create("p:ana", "Ana", "ana@x.com", "t:checkout", JAN1));
    structure.savePerson(Person.create("p:bruno", "Bruno", null, "t:checkout", JAN1));
    structure.savePerson(Person.create("p:novo", "Novo", null, "t:antifraude", JAN1));
    structure.saveRepository(new Repository("checkout-api", "org", "Pag", "t:checkout", null));
    structure.saveIdentity(new CommitterIdentity("ana@x.com", "Ana", "p:ana", 2));
    accounts.save(
        new UserAccount(
            "u:ana", "Ana", "ana@x.com", Role.MANAGER, AccountStatus.ACTIVE, "p:ana", "h"));
    events.add(event("c1", EventType.COMMIT, LocalDate.of(2026, 11, 10), "ana@x.com"));
    events.add(event("c2", EventType.COMMIT, LocalDate.of(2026, 12, 10), "ana@x.com"));

    AuditTrail audit = new AuditTrail(auditLog, structure, accounts, CLOCK);
    EventStorePort store = new Events();
    ObjectMapper mapper =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    mvc =
        MockMvcBuilders.standaloneSetup(
                new LifecycleController(
                    new PersonLifecycleService(structure, accounts, audit, CLOCK),
                    new NodeLifecycleService(structure, audit, CLOCK),
                    audit),
                new ImpactController(new AdminImpactService(structure, store, accounts, CLOCK)))
            .setControllerAdvice(new AdminExceptionHandler())
            .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
            .build();
  }

  @Test
  void leavingATeamAnswersWithAnUndoableRecordNamingTheActor() throws Exception {
    mvc.perform(json(post("/api/admin/people/p:bruno/leave-team"), "{\"lastDay\":\"2026-11-30\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("person.leave-team"))
        .andExpect(jsonPath("$.actorName").value("Admin Root"))
        .andExpect(jsonPath("$.targetName").value("Bruno"))
        .andExpect(jsonPath("$.detail").value("Saiu de Checkout · último dia 30/11/2026"))
        .andExpect(jsonPath("$.undoable").value(true))
        .andExpect(jsonPath("$.undone").value(false));

    assertThat(structure.findPerson("p:bruno").orElseThrow().currentTeamId()).isEmpty();
  }

  @Test
  void aFutureDateIsRejectedAndNothingChanges() throws Exception {
    mvc.perform(json(post("/api/admin/people/p:bruno/leave-team"), "{\"lastDay\":\"2026-12-15\"}"))
        .andExpect(status().isUnprocessableEntity());
    assertThat(structure.findPerson("p:bruno").orElseThrow().currentTeamId())
        .contains("t:checkout");
  }

  @Test
  void movingHandsOverTheManagementWhenAsked() throws Exception {
    mvc.perform(
            json(
                post("/api/admin/people/p:ana/team-change"),
                "{\"teamId\":\"t:antifraude\",\"effectiveDate\":\"2026-12-01\","
                    + "\"changeManager\":true,\"newManagerId\":\"p:bruno\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("person.move"));

    assertThat(structure.findPerson("p:ana").orElseThrow().currentTeamId())
        .contains("t:antifraude");
    assertThat(structure.findTeam("t:checkout").orElseThrow().managerId()).isEqualTo("p:bruno");
  }

  @Test
  void deactivatingDisablesTheAccountUnlessToldOtherwiseAndCanBeUndone() throws Exception {
    String body =
        mvc.perform(
                json(post("/api/admin/people/p:ana/deactivate"), "{\"lastDay\":\"2026-11-30\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.action").value("person.deactivate"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(accounts.findById("u:ana").orElseThrow().status()).isEqualTo(AccountStatus.DISABLED);
    assertThat(structure.findPerson("p:ana").orElseThrow().isActive()).isFalse();

    String id = new ObjectMapper().readTree(body).get("id").asText();
    mvc.perform(post("/api/admin/audit/" + id + "/undo").requestAttr(AuthWeb.USER, admin()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("undo"))
        .andExpect(jsonPath("$.undoable").value(false));
    assertThat(accounts.findById("u:ana").orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(structure.findPerson("p:ana").orElseThrow().currentTeamId()).contains("t:checkout");
    mvc.perform(post("/api/admin/audit/" + id + "/undo")).andExpect(status().isConflict());
  }

  @Test
  void reactivatingPlacesThePersonOnATeam() throws Exception {
    mvc.perform(
            json(
                post("/api/admin/people/p:bruno/deactivate"),
                "{\"lastDay\":\"2026-10-31\",\"disableAccount\":false}"))
        .andExpect(status().isOk());
    mvc.perform(
            json(
                post("/api/admin/people/p:bruno/reactivate"),
                "{\"teamId\":\"t:antifraude\",\"effectiveDate\":\"2026-12-01\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.detail").value("Entrou em Antifraude em 01/12/2026"));
  }

  @Test
  void deletingIsRefusedWithHistoryAndAllowedForAMistakenEntry() throws Exception {
    mvc.perform(delete("/api/admin/people/p:ana")).andExpect(status().isConflict());
    mvc.perform(delete("/api/admin/people/p:novo").requestAttr(AuthWeb.USER, admin()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("person.delete"))
        .andExpect(jsonPath("$.undoable").value(false));
    assertThat(structure.findPerson("p:novo")).isEmpty();
    mvc.perform(delete("/api/admin/people/p:novo")).andExpect(status().isNotFound());
  }

  @Test
  void renamingArchivingAndRestoringNodes() throws Exception {
    mvc.perform(json(put("/api/admin/teams/t:checkout"), "{\"name\":\"Checkout Web\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.detail").value("Antes: Checkout"));
    mvc.perform(json(put("/api/admin/verticals/v:pag"), "{\"name\":\"Meios\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.targetName").value("Meios"));

    mvc.perform(json(post("/api/admin/verticals/v:pag/archive"), "{}"))
        .andExpect(status().isConflict());
    mvc.perform(
            json(
                post("/api/admin/teams/t:checkout/archive"),
                "{\"lastDay\":\"2026-11-30\",\"movePeopleToTeamId\":\"t:antifraude\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("team.archive"))
        .andExpect(jsonPath("$.undoable").value(true));
    assertThat(structure.findTeam("t:checkout").orElseThrow().isArchived()).isTrue();
    assertThat(structure.findPerson("p:bruno").orElseThrow().currentTeamId())
        .contains("t:antifraude");

    mvc.perform(post("/api/admin/teams/t:checkout/restore"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("team.restore"));
    mvc.perform(json(post("/api/admin/teams/t:antifraude/archive"), "{}"))
        .andExpect(status().isOk());
    mvc.perform(json(post("/api/admin/teams/t:checkout/archive"), "{}")).andExpect(status().isOk());
    mvc.perform(json(post("/api/admin/verticals/v:pag/archive"), "{\"lastDay\":\"2026-12-14\"}"))
        .andExpect(status().isOk());
    mvc.perform(post("/api/admin/verticals/v:pag/restore")).andExpect(status().isOk());
  }

  @Test
  void theRecordListsChangesMostRecentFirst() throws Exception {
    mvc.perform(json(post("/api/admin/people/p:bruno/leave-team"), "{}"))
        .andExpect(status().isOk());
    mvc.perform(json(put("/api/admin/teams/t:checkout"), "{\"name\":\"C\"}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/admin/audit"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].action").value("team.rename"))
        .andExpect(jsonPath("$[1].action").value("person.leave-team"))
        .andExpect(jsonPath("$[1].occurredAt").value("2026-12-14T12:00:00Z"));
  }

  @Test
  void theImpactPreviewCountsOnTheRealEvents() throws Exception {
    mvc.perform(get("/api/admin/impact/people/p:ana").param("date", "2026-11-30"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.teamName").value("Checkout"))
        .andExpect(jsonPath("$.eventsTotal").value(2))
        .andExpect(jsonPath("$.eventsKept").value(1))
        .andExpect(jsonPath("$.eventsAfter").value(1))
        .andExpect(jsonPath("$.manages[0].name").value("Checkout"))
        .andExpect(jsonPath("$.account.email").value("ana@x.com"))
        .andExpect(jsonPath("$.deletable").value(false));
    mvc.perform(get("/api/admin/impact/teams/t:checkout"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eventsKept").value(2))
        .andExpect(jsonPath("$.members.length()").value(2))
        .andExpect(jsonPath("$.repositories[0].key").value("checkout-api"));
    mvc.perform(get("/api/admin/impact/verticals/v:pag"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.activeTeams.length()").value(2));
    mvc.perform(get("/api/admin/impact/repositories/checkout-api"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.teamName").value("Checkout"))
        .andExpect(jsonPath("$.events").value(0));
    mvc.perform(get("/api/admin/impact/people/p:ghost")).andExpect(status().isNotFound());
  }

  private static MockHttpServletRequestBuilder json(
      MockHttpServletRequestBuilder request, String body) {
    return request
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .requestAttr(AuthWeb.USER, admin());
  }

  private static AuthenticatedUser admin() {
    UserAccount account =
        new UserAccount(
            "u:admin", "Admin Root", "admin@x.com", Role.ADMIN, AccountStatus.ACTIVE, null, "h");
    return new AuthenticatedUser(
        account, new AccessScope(true, true, Set.of(), Set.of(), Set.of()));
  }

  private static RawEvent event(String id, EventType type, LocalDate day, String identity) {
    return new RawEvent(
        id,
        type,
        day.atStartOfDay(ZoneOffset.UTC).toInstant(),
        "infra",
        identity,
        1.0,
        null,
        false,
        Map.of());
  }

  private final class Events implements EventStorePort {
    @Override
    public void saveAll(Collection<RawEvent> batch) {
      events.addAll(batch);
    }

    @Override
    public List<RawEvent> findByTypeBetween(EventType type, Instant from, Instant to) {
      return findByType(type);
    }

    @Override
    public List<RawEvent> findByType(EventType type) {
      return events.stream().filter(e -> e.type() == type).toList();
    }

    @Override
    public Set<String> parentWorkItemIds() {
      return Set.of();
    }

    @Override
    public long count() {
      return events.size();
    }
  }
}
