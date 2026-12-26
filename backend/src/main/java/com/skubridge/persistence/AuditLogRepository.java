package com.skubridge.persistence;

import org.springframework.data.repository.Repository;

public interface AuditLogRepository extends Repository<AuditLog, Long> {
    AuditLog save(AuditLog entity);
    java.util.Optional<AuditLog> findById(Long id);
    long count();
}
