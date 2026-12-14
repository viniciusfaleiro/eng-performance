package com.engperf.bootstrap.config;

import com.engperf.application.audit.AuditTrail;
import com.engperf.application.port.inbound.AdminImpactUseCase;
import com.engperf.application.port.inbound.NodeLifecycleUseCase;
import com.engperf.application.port.inbound.PersonLifecycleUseCase;
import com.engperf.application.port.outbound.AuditPort;
import com.engperf.application.port.outbound.EventStorePort;
import com.engperf.application.port.outbound.StructureRepositoryPort;
import com.engperf.application.port.outbound.UserAccountRepositoryPort;
import com.engperf.application.structure.AdminImpactService;
import com.engperf.application.structure.NodeLifecycleService;
import com.engperf.application.structure.PersonLifecycleService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the removal, archive and audit services. They run on the wall clock, not on the metrics
 * reference date: "today" for a removal and the time of a recorded change are real time.
 */
@Configuration
public class LifecycleWiring {

  @Bean
  AuditTrail auditTrail(
      AuditPort audit, StructureRepositoryPort structure, UserAccountRepositoryPort accounts) {
    return new AuditTrail(audit, structure, accounts, Clock.systemDefaultZone());
  }

  @Bean
  PersonLifecycleUseCase personLifecycleUseCase(
      StructureRepositoryPort structure, UserAccountRepositoryPort accounts, AuditTrail audit) {
    return new PersonLifecycleService(structure, accounts, audit, Clock.systemDefaultZone());
  }

  @Bean
  NodeLifecycleUseCase nodeLifecycleUseCase(StructureRepositoryPort structure, AuditTrail audit) {
    return new NodeLifecycleService(structure, audit, Clock.systemDefaultZone());
  }

  @Bean
  AdminImpactUseCase adminImpactUseCase(
      StructureRepositoryPort structure,
      EventStorePort events,
      UserAccountRepositoryPort accounts) {
    return new AdminImpactService(structure, events, accounts, Clock.systemDefaultZone());
  }
}
