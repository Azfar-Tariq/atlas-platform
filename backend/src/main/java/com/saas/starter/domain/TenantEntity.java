package com.saas.starter.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

@MappedSuperclass
@EntityListeners(TenantListener.class)
@Filter(name = "tenantFilter", condition = "organization_id = :organizationId")
public abstract class TenantEntity implements TenantAware {

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    @Override
    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }
}
