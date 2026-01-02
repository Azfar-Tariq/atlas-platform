package com.saas.starter.dto;

import com.saas.starter.domain.OrganizationMember;
import java.time.LocalDateTime;

public class MembershipDto {

    private Long id;
    private Long organizationId;
    private String organizationName;
    private String organizationSlug;
    private String role;
    private String status;
    private LocalDateTime joinedAt;

    public static MembershipDto fromEntity(OrganizationMember member) {
        MembershipDto dto = new MembershipDto();
        dto.setId(member.getId());
        dto.setOrganizationId(member.getOrganization().getId());
        dto.setOrganizationName(member.getOrganization().getName());
        dto.setOrganizationSlug(member.getOrganization().getSlug());
        dto.setRole(member.getRole().name());
        dto.setStatus(member.getStatus().name());
        dto.setJoinedAt(member.getJoinedAt());
        return dto;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }

    public String getOrganizationName() {
        return organizationName;
    }

    public void setOrganizationName(String organizationName) {
        this.organizationName = organizationName;
    }

    public String getOrganizationSlug() {
        return organizationSlug;
    }

    public void setOrganizationSlug(String organizationSlug) {
        this.organizationSlug = organizationSlug;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(LocalDateTime joinedAt) {
        this.joinedAt = joinedAt;
    }
}
