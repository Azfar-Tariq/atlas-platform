package com.saas.starter.controller;

import com.saas.starter.security.CurrentUser;
import com.saas.starter.security.UserPrincipal;
import com.saas.starter.dto.ProjectRequest;
import com.saas.starter.dto.ProjectResponse;
import com.saas.starter.service.ProjectService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

  private final ProjectService projectService;

  public ProjectController(ProjectService projectService) {
    this.projectService = projectService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ProjectResponse createProject(
    @Valid @RequestBody ProjectRequest request,
    @CurrentUser UserPrincipal user
  ) {
    return projectService.createProject(request,user.getId());
  }
}