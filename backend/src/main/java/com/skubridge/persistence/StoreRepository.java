package com.skubridge.persistence;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface StoreRepository extends Repository<Store, Long> {
    Store save(Store entity);
    Optional<Store> findById(Long id);
    long count();
    Optional<Store> findByCode(String code);
}
