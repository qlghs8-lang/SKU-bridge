package com.skubridge.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "import_jobs")
public class ImportJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long storeId;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant appliedAt;

    protected ImportJob() {}

    public ImportJob(Long storeId, String status, Instant createdAt) {
        this.storeId = storeId;
        this.status = status;
        this.createdAt = createdAt;
    }

    public void apply(Instant at) {
        status = "APPLIED";
        appliedAt = at;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getAppliedAt() { return appliedAt; }
}
