package com.saas.starter.domain;

public interface TenantAware {

    void setOrganizationId(Long organizationId);

    Long getOrganizationId();
}
