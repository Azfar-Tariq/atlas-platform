package com.saas.starter.dto;

import com.saas.starter.domain.Organization;
import java.time.LocalDateTime;

public class OrganizationDto {

    private Long id;
    private String name;
    private String slug;
    private String status;
    private LocalDateTime createdAt;

    public static OrganizationDto fromEntity(Organization organization) {
        OrganizationDto dto = new OrganizationDto();
        dto.setId(organization.getId());
        dto.setName(organization.getName());
        dto.setSlug(organization.getSlug());
        dto.setStatus(organization.getStatus().name());
        dto.setCreatedAt(organization.getCreatedAt());
        return dto;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
