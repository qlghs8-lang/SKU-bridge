package com.skubridge.persistence;

import org.springframework.data.repository.Repository;

public interface ImportJobRepository extends Repository<ImportJob, Long> {
    ImportJob save(ImportJob entity);
    java.util.Optional<ImportJob> findById(Long id);
    long count();
}
