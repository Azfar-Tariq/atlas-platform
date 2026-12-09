package com.saas.starter.service;

import com.saas.starter.workflow.WorkspaceAccess;
import com.saas.starter.security.TenantContext;
import com.saas.starter.domain.OrganizationMember.MemberRole;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import com.saas.starter.domain.Project;
import com.saas.starter.dto.ProjectRequest;
import com.saas.starter.dto.ProjectResponse;
import com.saas.starter.repository.ProjectRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProjectService {

  private final ProjectRepository projectRepository;

  private final WorkspaceAccess access;

  public ProjectService(ProjectRepository projectRepository, WorkspaceAccess access) {
    this.access = access;
    this.projectRepository = projectRepository;
  }

  public ProjectResponse createProject(ProjectRequest request, long actor) {
    Long organizationId = TenantContext.getOrganizationId();
    if (organizationId == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Workspace required");
    if (access.role(organizationId,actor) == MemberRole.VIEWER)
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Viewer access");

    Project project = new Project();

    project.setName(request.getName());
    project.setDescription(request.getDescription());

    Project saved = projectRepository.save(project);

    return new ProjectResponse(
      saved.getId(),
      saved.getName(),
      saved.getDescription(),
      saved.getStatus().name()
    );
  }
}