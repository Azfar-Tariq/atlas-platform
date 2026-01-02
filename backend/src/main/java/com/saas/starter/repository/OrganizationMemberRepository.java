package com.saas.starter.repository;

import com.saas.starter.domain.OrganizationMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, Long> {

    List<OrganizationMember> findByUserId(Long userId);

    List<OrganizationMember> findByOrganizationId(Long organizationId);

    Optional<OrganizationMember> findByOrganizationIdAndUserId(Long organizationId, Long userId);

    @Query("SELECT om FROM OrganizationMember om WHERE om.organization.slug = :orgSlug AND om.user.id = :userId")
    Optional<OrganizationMember> findByOrganizationSlugAndUserId(String orgSlug, Long userId);
}
