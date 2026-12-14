package com.engperf.adapter.outbound.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** JPA mapping for one recorded admin change. {@code undo} is stored as jsonb (a JSON string). */
@Entity
@Table(name = "admin_audit")
public class AdminAuditEntity {

  @Id private String id;

  @Column(name = "occurred_at", nullable = false)
  private Instant occurredAt;

  @Column(name = "actor_account_id")
  private String actorAccountId;

  @Column(name = "actor_name", nullable = false)
  private String actorName;

  @Column(nullable = false)
  private String action;

  @Column(name = "target_type", nullable = false)
  private String targetType;

  @Column(name = "target_id")
  private String targetId;

  @Column(name = "target_name", nullable = false)
  private String targetName;

  @Column(nullable = false)
  private String detail;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column
  private String undo;

  @Column(name = "undone_at")
  private Instant undoneAt;

  protected AdminAuditEntity() {}

  /** Maps a recorded change; {@code undoJson} is the JSON encoding of its undo snapshot. */
  public AdminAuditEntity(com.engperf.domain.audit.AuditEntry source, String undoJson) {
    this.id = source.id();
    this.occurredAt = source.occurredAt();
    this.actorAccountId = source.actorAccountId();
    this.actorName = source.actorName();
    this.action = source.action();
    this.targetType = source.targetType();
    this.targetId = source.targetId();
    this.targetName = source.targetName();
    this.detail = source.detail();
    this.undo = undoJson;
    this.undoneAt = source.undoneAt();
  }

  public String getId() {
    return id;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }

  public String getActorAccountId() {
    return actorAccountId;
  }

  public String getActorName() {
    return actorName;
  }

  public String getAction() {
    return action;
  }

  public String getTargetType() {
    return targetType;
  }

  public String getTargetId() {
    return targetId;
  }

  public String getTargetName() {
    return targetName;
  }

  public String getDetail() {
    return detail;
  }

  public String getUndo() {
    return undo;
  }

  public Instant getUndoneAt() {
    return undoneAt;
  }
}
