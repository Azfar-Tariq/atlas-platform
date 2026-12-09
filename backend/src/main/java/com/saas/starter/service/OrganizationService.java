package com.saas.starter.service;

import com.saas.starter.domain.Organization;
import com.saas.starter.dto.OrganizationDto;
import com.saas.starter.exception.NotFoundException;
import com.saas.starter.repository.OrganizationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;

    public OrganizationService(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @Transactional(readOnly = true)
    public OrganizationDto getOrganizationBySlug(String slug, Long userId) {
        Organization organization = organizationRepository.visibleTo(userId, slug).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Organization not found"));
        return OrganizationDto.fromEntity(organization);
    }

    @Transactional(readOnly = true)
    public List<OrganizationDto> getAllOrganizations(Long userId) {
        return organizationRepository.visibleTo(userId, null).stream()
                .map(OrganizationDto::fromEntity)
                .collect(Collectors.toList());
    }
}
