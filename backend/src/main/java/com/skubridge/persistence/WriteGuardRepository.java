package com.skubridge.persistence;

import org.springframework.data.repository.Repository;

public interface WriteGuardRepository extends Repository<WriteGuard, Integer> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select g from WriteGuard g where g.id = 1")
    WriteGuard lockSingleton();
}
