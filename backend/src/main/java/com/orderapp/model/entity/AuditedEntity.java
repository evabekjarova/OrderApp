package com.orderapp.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDateTime;

@Getter
@MappedSuperclass
public abstract class AuditedEntity extends BaseEntity {

    @Generated
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime2(3)")
    private LocalDateTime createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE}, sql = "SYSUTCDATETIME()")
    @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2(3)")
    private LocalDateTime updatedAt;
}
