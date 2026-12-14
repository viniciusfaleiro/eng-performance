package com.engperf.application.port.outbound;

import com.engperf.domain.audit.AuditEntry;
import java.util.List;
import java.util.Optional;

/** Outbound port for the record of administrative changes. */
public interface AuditPort {

  AuditEntry save(AuditEntry entry);

  Optional<AuditEntry> findById(String id);

  /** The most recent entries first, at most {@code limit}. */
  List<AuditEntry> findRecent(int limit);
}
