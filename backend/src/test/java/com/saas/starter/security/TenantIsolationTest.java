package com.saas.starter.security;

import com.saas.starter.repository.OrganizationMemberRepository;
import com.saas.starter.repository.OrganizationRepository;
import com.saas.starter.repository.UserRepository;

import com.saas.starter.domain.Organization;
import com.saas.starter.domain.OrganizationMember;
import com.saas.starter.domain.User;
import com.saas.starter.security.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
public class TenantIsolationTest {

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationMemberRepository organizationMemberRepository;

    @Autowired
    private EntityManager entityManager;

    private Organization org1;
    private Organization org2;
    private User user1;

    @BeforeEach
    public void setup() {
        // Create Org 1
        org1 = new Organization();
        org1.setName("Org 1");
        org1.setSlug("org-1");
        org1 = organizationRepository.save(org1);

        // Create Org 2
        org2 = new Organization();
        org2.setName("Org 2");
        org2.setSlug("org-2");
        org2 = organizationRepository.save(org2);

        // Create User
        user1 = new User();
        user1.setEmail("user1@example.com");
        user1.setPasswordHash("hash");
        user1.setFirstName("User");
        user1.setLastName("One");
        user1.setCreatedAt(LocalDateTime.now());
        user1.setUpdatedAt(LocalDateTime.now());
        user1 = userRepository.save(user1);

        // Add Member to Org 1
        OrganizationMember member1 = new OrganizationMember();
        member1.setOrganization(org1);
        member1.setUser(user1);
        member1.setRole(OrganizationMember.MemberRole.MEMBER);
        member1.setStatus(OrganizationMember.MemberStatus.ACTIVE);
        organizationMemberRepository.save(member1);

        // Add Member to Org 2
        OrganizationMember member2 = new OrganizationMember();
        member2.setOrganization(org2);
        member2.setUser(user1);
        member2.setRole(OrganizationMember.MemberRole.MEMBER);
        member2.setStatus(OrganizationMember.MemberStatus.ACTIVE);
        organizationMemberRepository.save(member2);

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    public void testIsolation_UserSeesOnlyOrg1Members() {
        // Simulate User in Org 1
        TenantContext.setOrganizationId(org1.getId());

        List<OrganizationMember> members = organizationMemberRepository.findAll();

        assertEquals(1, members.size(), "Should only find 1 member for Org 1");
        assertEquals(org1.getId(), members.get(0).getOrganization().getId(), "Member should belong to Org 1");

        TenantContext.clear();
    }

    @Test
    public void testIsolation_UserSeesOnlyOrg2Members() {
        // Simulate User in Org 2
        TenantContext.setOrganizationId(org2.getId());

        List<OrganizationMember> members = organizationMemberRepository.findAll();

        assertEquals(1, members.size(), "Should only find 1 member for Org 2");
        assertEquals(org2.getId(), members.get(0).getOrganization().getId(), "Member should belong to Org 2");

        TenantContext.clear();
    }

    @Test
    public void missingContextHidesMemberships() {
        TenantContext.clear();
        assertTrue(organizationMemberRepository.findAll().isEmpty());
    }
}
