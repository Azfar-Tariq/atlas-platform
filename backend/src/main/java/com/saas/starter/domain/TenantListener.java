package com.saas.starter.domain;

import com.saas.starter.security.TenantContext;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;

public class TenantListener {

    @PrePersist
    public void setOrganizationId(Object entity) {
        if (entity instanceof TenantAware row) {
            Long tenant = TenantContext.getOrganizationId();
            if (tenant == null) throw new IllegalStateException("Tenant context required");
            if (row.getOrganizationId() == null) row.setOrganizationId(tenant);
            checkOrganizationId(entity);
        }
    }

    @PreUpdate
    @PreRemove
    public void checkOrganizationId(Object entity) {
        if (entity instanceof TenantAware row && (TenantContext.getOrganizationId() == null ||
                !TenantContext.getOrganizationId().equals(row.getOrganizationId()))) {
            throw new IllegalStateException("Tenant mismatch");
        }
    }
}
