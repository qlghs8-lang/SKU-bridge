package com.skubridge.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "barcode_aliases")
@Immutable
public class BarcodeAlias {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long skuId;

    @Column(nullable = false, length = 32)
    private String barcode;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected BarcodeAlias() {}

    public BarcodeAlias(Long skuId, String barcode, Instant createdAt) {
        this.skuId = skuId;
        this.barcode = barcode;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getSkuId() { return skuId; }
    public String getBarcode() { return barcode; }
    public Instant getCreatedAt() { return createdAt; }
}
