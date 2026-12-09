package com.saas.starter.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.saas.starter.domain.OrganizationMember;
import com.saas.starter.domain.OrganizationMember.MemberStatus;

@Repository
public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, Long> {

    List<OrganizationMember> findByUserId(Long userId);

    List<OrganizationMember> findByOrganization_Id(Long organizationId);

    // Authentication bootstrap runs before a tenant exists. This query is restricted to the verified account.
    @Query(value = """
            SELECT m.* FROM organization_members m JOIN organizations o ON o.id=m.organization_id
            WHERE m.user_id=:userId AND m.status='ACTIVE' AND o.status='ACTIVE' ORDER BY m.id LIMIT 1
            """, nativeQuery=true)
    Optional<OrganizationMember> defaultActiveMembership(Long userId);

    Optional<OrganizationMember> findByOrganization_IdAndUserId(Long organizationId, Long userId);

    @Query("SELECT om FROM OrganizationMember om WHERE om.organization.slug = :orgSlug AND om.user.id = :userId")
    Optional<OrganizationMember> findByOrganizationSlugAndUserId(String orgSlug, Long userId);
}
