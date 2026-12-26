package com.skubridge.persistence;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface SourceMappingRepository extends Repository<SourceMapping, Long> {
    SourceMapping save(SourceMapping entity);
    Optional<SourceMapping> findById(Long id);
    long count();
    Optional<SourceMapping> findByStoreIdAndExternalProductIdAndExternalOptionId(
            Long storeId, String externalProductId, String externalOptionId);
}
