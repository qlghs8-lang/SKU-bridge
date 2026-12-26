package com.skubridge.persistence;

import org.springframework.data.repository.Repository;

public interface SkuRepository extends Repository<Sku, Long> {
    Sku save(Sku entity);
    java.util.Optional<Sku> findById(Long id);
    long count();
}
