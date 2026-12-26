package com.skubridge.persistence;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface RetryAttemptRepository extends Repository<RetryAttempt, Long> {
    RetryAttempt save(RetryAttempt entity);
    Optional<RetryAttempt> findById(Long id);
    long count();
    Optional<RetryAttempt> findByExceptionIdAndRequestId(Long exceptionId, String requestId);
}
