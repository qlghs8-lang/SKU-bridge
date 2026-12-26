package com.skubridge.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "exception_cases")
public class ExceptionCase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long importRowId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json", updatable = false)
    private String originalPayload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private String workingPayload;

    @Column(nullable = false, length = 48)
    private String errorCode;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false)
    private int attemptCount;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant resolvedAt;

    @Column(length = 500)
    private String latestReason;

    protected ExceptionCase() {}

    public ExceptionCase(Long importRowId, String originalPayload, String workingPayload,
            String errorCode, String status, Instant createdAt) {
        this.importRowId = importRowId;
        this.originalPayload = originalPayload;
        this.workingPayload = workingPayload;
        this.errorCode = errorCode;
        this.status = status;
        this.createdAt = createdAt;
    }

    public void recordAttempt(String error, Instant at) {
        attemptCount++;
        if (error != null) errorCode = error;
        else {
            status = "RESOLVED";
            resolvedAt = at;
        }
    }

    public Long getId() { return id; }
    public Long getImportRowId() { return importRowId; }
    public String getOriginalPayload() { return originalPayload; }
    public String getWorkingPayload() { return workingPayload; }
    public String getErrorCode() { return errorCode; }
    public String getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public String getLatestReason() { return latestReason; }
}
