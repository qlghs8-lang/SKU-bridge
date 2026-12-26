package com.skubridge.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "audit_logs")
@Immutable
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String targetType;

    private Long targetId;

    @Column(nullable = false, length = 48)
    private String action;

    @Column(nullable = false, length = 32)
    private String actor;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private String beforeJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private String afterJson;

    @Column(length = 500)
    private String reason;

    @Column(nullable = false, length = 64)
    private String correlationId;

    @Column(nullable = false)
    private Instant occurredAt;

    protected AuditLog() {}

    public AuditLog(String targetType, Long targetId, String action,
            String actor, String beforeJson, String afterJson,
            String reason, String correlationId, Instant occurredAt) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.action = action;
        this.actor = actor;
        this.beforeJson = beforeJson;
        this.afterJson = afterJson;
        this.reason = reason;
        this.correlationId = correlationId;
        this.occurredAt = occurredAt;
    }

    public Long getId() { return id; }
    public String getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
    public String getAction() { return action; }
    public String getActor() { return actor; }
    public String getBeforeJson() { return beforeJson; }
    public String getAfterJson() { return afterJson; }
    public String getReason() { return reason; }
    public String getCorrelationId() { return correlationId; }
    public Instant getOccurredAt() { return occurredAt; }
}
