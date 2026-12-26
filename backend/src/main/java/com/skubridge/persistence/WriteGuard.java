package com.skubridge.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "write_guard")
@Immutable
public class WriteGuard {
    @Id
    private Integer id;

    protected WriteGuard() {}

    public Integer getId() { return id; }
}
