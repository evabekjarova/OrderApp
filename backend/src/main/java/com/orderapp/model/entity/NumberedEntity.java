package com.orderapp.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import lombok.Getter;
import org.hibernate.annotations.Generated;

@Getter
@MappedSuperclass
public abstract class NumberedEntity extends AuditedEntity {

    @Generated
    @Column(name = "business_sequence", nullable = false, updatable = false)
    private Long businessSequence;

    @Version
    @Column(name = "version", nullable = false)
    private long version;
}
