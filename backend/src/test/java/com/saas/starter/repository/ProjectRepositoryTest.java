package com.saas.starter.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.saas.starter.domain.Organization;
import com.saas.starter.domain.Project;

import jakarta.transaction.Transactional;

@SpringBootTest
@Transactional
class ProjectRepositoryTest {

  @Autowired
  private ProjectRepository projectRepository;

  @Autowired
  private OrganizationRepository organizationRepository;

  @Test
  void shouldSaveProject() {

    Organization organization = new Organization();
    organization.setName("Test Organization");
    organization.setSlug("test-org");

    organizationRepository.save(organization);

    Project project = new Project();
    project.setOrganization(organization);
    project.setName("Atlas Platform");

    com.saas.starter.security.TenantContext.setOrganizationId(organization.getId());
    try {
      projectRepository.saveAndFlush(project);
    } finally {
      com.saas.starter.security.TenantContext.clear();
    }

    assertNotNull(project.getId());
  }
}