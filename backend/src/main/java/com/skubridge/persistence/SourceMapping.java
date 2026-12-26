package com.skubridge.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "source_mappings")
@Immutable
public class SourceMapping {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long storeId;

    @Column(nullable = false)
    private Long skuId;

    @Column(nullable = false, length = 64)
    private String externalProductId;

    @Column(nullable = false, length = 64)
    private String externalOptionId;

    @Column(nullable = false, length = 64)
    private String sourceSkuCode;

    @Column(nullable = false, length = 64)
    private String targetCode;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected SourceMapping() {}

    public SourceMapping(Long storeId, Long skuId, String externalProductId,
            String externalOptionId, String sourceSkuCode, String targetCode,
            Instant createdAt) {
        this.storeId = storeId;
        this.skuId = skuId;
        this.externalProductId = externalProductId;
        this.externalOptionId = externalOptionId;
        this.sourceSkuCode = sourceSkuCode;
        this.targetCode = targetCode;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getSkuId() { return skuId; }
    public String getExternalProductId() { return externalProductId; }
    public String getExternalOptionId() { return externalOptionId; }
    public String getSourceSkuCode() { return sourceSkuCode; }
    public String getTargetCode() { return targetCode; }
    public Instant getCreatedAt() { return createdAt; }
}
