package com.saas.starter.controller;

import com.saas.starter.dto.OrganizationDto;
import com.saas.starter.service.OrganizationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.saas.starter.security.CurrentUser;
import com.saas.starter.security.UserPrincipal;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public ResponseEntity<List<OrganizationDto>> getAllOrganizations(@CurrentUser UserPrincipal user) {
        List<OrganizationDto> organizations = organizationService.getAllOrganizations(user.getId());
        return ResponseEntity.ok(organizations);
    }

    @GetMapping("/{slug}")
    public ResponseEntity<OrganizationDto> getOrganizationBySlug(@PathVariable String slug, @CurrentUser UserPrincipal user) {
        OrganizationDto organization = organizationService.getOrganizationBySlug(slug,user.getId());
        return ResponseEntity.ok(organization);
    }
}
