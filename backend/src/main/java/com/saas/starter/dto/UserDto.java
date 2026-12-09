package com.saas.starter.dto;

import com.saas.starter.domain.OrganizationMember.MemberStatus;
import com.saas.starter.domain.Organization.OrganizationStatus;
import com.saas.starter.domain.User;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

public class UserDto {

    private Long id;
    private String email;
    private String firstName;
    private String lastName;
    private String status;
    private Boolean emailVerified;
    private List<MembershipDto> organizations;
    private LocalDateTime createdAt;

    public static UserDto fromEntity(User user) {
        UserDto dto = new UserDto();
        dto.setId(user.getId());
        dto.setEmail(user.getEmail());
        dto.setFirstName(user.getFirstName());
        dto.setLastName(user.getLastName());
        dto.setStatus(user.getStatus().name());
        dto.setEmailVerified(user.getEmailVerified());
        dto.setCreatedAt(user.getCreatedAt());
        dto.setOrganizations(
            user.getMemberships().stream()
                .filter(m -> m.getStatus() == MemberStatus.ACTIVE
                        && m.getOrganization().getStatus() == OrganizationStatus.ACTIVE)
                .map(MembershipDto::fromEntity)
                .collect(Collectors.toList())
        );
        return dto;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Boolean getEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(Boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public List<MembershipDto> getOrganizations() {
        return organizations;
    }

    public void setOrganizations(List<MembershipDto> organizations) {
        this.organizations = organizations;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
