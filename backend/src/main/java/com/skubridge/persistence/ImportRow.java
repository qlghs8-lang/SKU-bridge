package com.skubridge.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "import_rows")
public class ImportRow {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long jobId;

    @Column(nullable = false, updatable = false)
    private int rowNo;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json", updatable = false)
    private String originalPayload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json", updatable = false)
    private String normalizedPayload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json", updatable = false)
    private String previewPlan;

    @Column(length = 24)
    private String appliedAction;

    @Column(length = 48)
    private String appliedErrorCode;

    @Column(length = 64)
    private String appliedTargetCode;

    private Long appliedSkuId;

    protected ImportRow() {}

    public ImportRow(Long jobId, int rowNo, String originalPayload,
            String normalizedPayload, String previewPlan) {
        this.jobId = jobId;
        this.rowNo = rowNo;
        this.originalPayload = originalPayload;
        this.normalizedPayload = normalizedPayload;
        this.previewPlan = previewPlan;
    }

    public void apply(String action, String error, String target, Long skuId) {
        appliedAction = action;
        appliedErrorCode = error;
        appliedTargetCode = target;
        appliedSkuId = skuId;
    }

    public Long getId() { return id; }
    public Long getJobId() { return jobId; }
    public int getRowNo() { return rowNo; }
    public String getOriginalPayload() { return originalPayload; }
    public String getNormalizedPayload() { return normalizedPayload; }
    public String getPreviewPlan() { return previewPlan; }
    public String getAppliedAction() { return appliedAction; }
    public String getAppliedErrorCode() { return appliedErrorCode; }
    public String getAppliedTargetCode() { return appliedTargetCode; }
    public Long getAppliedSkuId() { return appliedSkuId; }
}
