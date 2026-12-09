package com.saas.starter.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "projects")
@org.hibernate.annotations.Filter(
  name = "tenantFilter",
  condition = "organization_id = :organizationId"
)
public class Project extends TenantEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "organization_id",
      nullable = false,
      insertable = false,
      updatable = false
  )
  private Organization organization;

  @Column(nullable = false)
  private String name;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 50)
  private ProjectStatus status = ProjectStatus.ACTIVE;

  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  @PrePersist
  protected void onCreate() {
      createdAt = LocalDateTime.now();
      updatedAt = LocalDateTime.now();
  }

  @PreUpdate
  protected void onUpdate() {
      updatedAt = LocalDateTime.now();
  }

  public Long getId() {
      return id;
  }

  public void setId(Long id) {
      this.id = id;
  }

  public Organization getOrganization() {
      return organization;
  }

  public void setOrganization(Organization organization) {
      this.organization = organization;

      if (organization != null) {
          setOrganizationId(organization.getId());
      }
  }

  public String getName() {
      return name;
  }

  public void setName(String name) {
      this.name = name;
  }

  public String getDescription() {
      return description;
  }

  public void setDescription(String description) {
      this.description = description;
  }

  public ProjectStatus getStatus() {
      return status;
  }

  public void setStatus(ProjectStatus status) {
      this.status = status;
  }

  public LocalDateTime getCreatedAt() {
      return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
      return updatedAt;
  }
}