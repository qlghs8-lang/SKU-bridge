package com.skubridge.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "retry_attempts")
@Immutable
public class RetryAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long exceptionId;

    @Column(nullable = false, length = 64)
    private String requestId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private String outcomeJson;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected RetryAttempt() {}

    public RetryAttempt(Long exceptionId, String requestId, String outcomeJson,
            Instant createdAt) {
        this.exceptionId = exceptionId;
        this.requestId = requestId;
        this.outcomeJson = outcomeJson;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getExceptionId() { return exceptionId; }
    public String getRequestId() { return requestId; }
    public String getOutcomeJson() { return outcomeJson; }
    public Instant getCreatedAt() { return createdAt; }
}
