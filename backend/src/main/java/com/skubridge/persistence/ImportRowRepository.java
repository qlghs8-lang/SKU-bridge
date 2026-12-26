package com.skubridge.persistence;

import org.springframework.data.repository.Repository;

public interface ImportRowRepository extends Repository<ImportRow, Long> {
    ImportRow save(ImportRow entity);
    java.util.Optional<ImportRow> findById(Long id);
    long count();
    java.util.List<ImportRow> findByJobIdOrderByRowNo(Long jobId);
}
