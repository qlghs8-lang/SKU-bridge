package com.skubridge.persistence;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface ExceptionCaseRepository extends Repository<ExceptionCase, Long> {
    ExceptionCase save(ExceptionCase entity);
    Optional<ExceptionCase> findById(Long id);
    long count();
    Optional<ExceptionCase> findByImportRowId(Long importRowId);
}
