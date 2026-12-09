package com.saas.starter.repository;

import org.springframework.data.jpa.repository.Query;
import java.util.List;
import com.saas.starter.domain.Organization;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface OrganizationRepository extends JpaRepository<Organization, Long> {

    // The account directory spans all of this user's memberships, independent of the default JWT tenant.
    @Query(value = """
            SELECT o.* FROM organizations o JOIN organization_members m ON m.organization_id=o.id
            WHERE o.status='ACTIVE' AND m.status='ACTIVE' AND m.user_id=:userId
              AND (CAST(:slug AS varchar) IS NULL OR o.slug=:slug) ORDER BY o.name
            """, nativeQuery = true)
    List<Organization> visibleTo(Long userId, String slug);

    Optional<Organization> findBySlug(String slug);

    boolean existsBySlug(String slug);
}
