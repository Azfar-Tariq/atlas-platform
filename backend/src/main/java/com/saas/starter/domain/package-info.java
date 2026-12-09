@org.hibernate.annotations.FilterDef(
    name = "tenantFilter",
    parameters = @org.hibernate.annotations.ParamDef(name = "organizationId", type = Long.class)
)
package com.saas.starter.domain;
