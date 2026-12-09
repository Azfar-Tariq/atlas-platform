package com.saas.starter.repository;

import com.saas.starter.domain.Project;
import com.saas.starter.domain.ProjectStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectRepository extends JpaRepository<Project, Long> {

  List<Project> findByOrganizationId(Long organizationId);

  List<Project> findByStatus(ProjectStatus status);

  List<Project> findByOrganizationIdAndStatus(
    Long organizationId,
    ProjectStatus status
  );
}