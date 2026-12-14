package com.engperf.adapter.outbound.persistence;

import com.engperf.application.port.outbound.AuditPort;
import com.engperf.domain.audit.AuditEntry;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL-backed adapter for {@link AuditPort}. */
@Component
@Transactional
public class JpaAuditRepository implements AuditPort {

  private final AdminAuditJpaRepository entries;

  public JpaAuditRepository(AdminAuditJpaRepository entries) {
    this.entries = entries;
  }

  @Override
  public AuditEntry save(AuditEntry entry) {
    entries.save(new AdminAuditEntity(entry, UndoSnapshotJson.write(entry.undo())));
    return entry;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<AuditEntry> findById(String id) {
    return entries.findById(id).map(JpaAuditRepository::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<AuditEntry> findRecent(int limit) {
    return entries.findAllByOrderByOccurredAtDesc(PageRequest.of(0, limit)).stream()
        .map(JpaAuditRepository::toDomain)
        .toList();
  }

  private static AuditEntry toDomain(AdminAuditEntity e) {
    return new AuditEntry(
        e.getId(),
        e.getOccurredAt(),
        e.getActorAccountId(),
        e.getActorName(),
        e.getAction(),
        e.getTargetType(),
        e.getTargetId(),
        e.getTargetName(),
        e.getDetail(),
        UndoSnapshotJson.read(e.getUndo()),
        e.getUndoneAt());
  }
}

/** Spring Data JPA repository for the admin audit record. */
interface AdminAuditJpaRepository extends JpaRepository<AdminAuditEntity, String> {
  List<AdminAuditEntity> findAllByOrderByOccurredAtDesc(PageRequest page);
}
