package com.saas.starter.workflow;

import com.saas.starter.domain.OrganizationMember.MemberRole;
import com.saas.starter.exception.BadRequestException;
import com.saas.starter.exception.NotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class MembershipService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate db;
    private final WorkspaceAccess access;
    private final JavaMailSender mail;
    private final String origin;
    private final String sender;

    MembershipService(JdbcTemplate db, WorkspaceAccess access, JavaMailSender mail,
            @Value("${ATLAS_WEB_ORIGIN:http://localhost:3000}") String origin,
            @Value("${ATLAS_MAIL_FROM:atlas@localhost.test}") String sender) {
        this.db = db;
        this.access = access;
        this.mail = mail;
        this.origin = origin;
        this.sender = sender;
    }

    public long invite(long org, long actor, Workflow.NewMember input) {
        requireOwner(org, actor);
        if (input.role() == MemberRole.OWNER) throw new BadRequestException("Use ownership transfer to appoint an owner");
        String email = input.email().strip();
        if (Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM organization_members m JOIN users u ON u.id=m.user_id
                              WHERE m.organization_id=? AND u.email=? AND m.status<>'DELETED')
                """, Boolean.class, org, email))) {
            throw WorkspaceAccess.conflict("This account already has a membership");
        }
        byte[] entropy = new byte[32];
        RANDOM.nextBytes(entropy);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
        long id = db.queryForObject("""
                INSERT INTO workspace_invitations(organization_id,email,role,token_hash,expires_at)
                VALUES (?,?,?,?,clock_timestamp() + interval '48 hours')
                ON CONFLICT (organization_id,email) DO UPDATE SET role=excluded.role,
                  token_hash=excluded.token_hash, expires_at=excluded.expires_at RETURNING id
                """, Long.class, org, email, input.role().name(), hash(code));
        String name = db.queryForObject("SELECT name FROM organizations WHERE id=?", String.class, org);
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(email);
        message.setSubject("Atlas workspace invitation");
        message.setText("""
                You have been invited to %s as %s.
                Sign in or register with this email address at %s/dashboard.
                Open Join a workspace and enter the invitation code below within 48 hours.

                Invitation code: %s
                """.formatted(name, input.role(), origin, code));
        event(org, actor, "INVITATION_SENT", "Invitation #" + id + " for role " + input.role());
        try {
            mail.send(message);
        } catch (MailException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invitation email could not be sent. Try again.");
        }
        return id;
    }

    public long accept(long actor, String code) {
        String digest = hash(code);
        long org = db.queryForList("SELECT organization_id FROM workspace_invitations WHERE token_hash=?",
                Long.class, digest).stream().findFirst().orElseThrow(MembershipService::invalidInvitation);
        access.lockOrganization(org, true);
        String role = db.queryForList("""
                DELETE FROM workspace_invitations i USING users u
                WHERE i.organization_id=? AND i.token_hash=? AND i.expires_at>clock_timestamp()
                  AND u.id=? AND u.status='ACTIVE' AND u.email=i.email RETURNING i.role
                """, String.class, org, digest, actor).stream().findFirst().orElseThrow(MembershipService::invalidInvitation);
        int joined = db.update("""
                INSERT INTO organization_members(organization_id,user_id,role) VALUES (?,?,?)
                ON CONFLICT (organization_id,user_id) DO UPDATE SET status='ACTIVE',role=excluded.role,joined_at=now()
                WHERE organization_members.status='DELETED'
                """, org, actor, role);
        if (joined != 1) throw WorkspaceAccess.conflict("This account already has a membership");
        db.update("UPDATE users SET email_verified=true WHERE id=?", actor);
        event(org, actor, "MEMBER_JOINED", "Accepted invitation as " + role);
        return org;
    }

    public long remove(long org, long actor, long target) {
        requireOwner(org, actor);
        if (db.update("""
                UPDATE organization_members SET status='DELETED'
                WHERE organization_id=? AND user_id=? AND status='ACTIVE'
                """, org, target) == 0) throw new NotFoundException("Member not found");
        if (!Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM organization_members m JOIN users u ON u.id=m.user_id
                  WHERE m.organization_id=? AND m.status='ACTIVE' AND m.role='OWNER' AND u.status='ACTIVE')
                """, Boolean.class, org))) throw WorkspaceAccess.conflict("The workspace needs an active owner");
        ensureReviewers(org);
        event(org, actor, "MEMBER_REMOVED", "Removed user #" + target);
        return target;
    }

    public long transfer(long org, long actor, long target) {
        requireOwner(org, actor);
        if (actor == target) throw new BadRequestException("Choose a different member");
        int promoted = db.update("""
                UPDATE organization_members m SET role='OWNER' FROM users u
                WHERE m.organization_id=? AND m.user_id=? AND m.status='ACTIVE' AND m.role<>'OWNER'
                  AND u.id=m.user_id AND u.status='ACTIVE'
                """, org, target);
        if (promoted == 0) throw new NotFoundException("Eligible member not found");
        db.update("UPDATE organization_members SET role='ADMIN' WHERE organization_id=? AND user_id=?", org, actor);
        ensureReviewers(org);
        event(org, actor, "OWNERSHIP_TRANSFERRED", "Transferred ownership to user #" + target);
        return target;
    }

    private void requireOwner(long org, long actor) {
        access.lockOrganization(org, true);
        if (access.role(org, actor) != MemberRole.OWNER) throw WorkspaceAccess.forbidden("Only an owner can manage members");
    }

    private void ensureReviewers(long org) {
        boolean stranded = Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM workflow_requests r JOIN workflow_definitions d
                  ON d.organization_id=r.organization_id AND d.id=r.definition_id
                  CROSS JOIN LATERAL jsonb_array_elements_text(d.stages) WITH ORDINALITY stage(role, ordinal)
                  WHERE r.organization_id=? AND r.status='PENDING' AND stage.ordinal>r.stage
                    AND NOT EXISTS(SELECT 1 FROM organization_members m JOIN users u ON u.id=m.user_id
                      WHERE m.organization_id=r.organization_id AND m.user_id<>r.requester_id
                        AND m.status='ACTIVE' AND u.status='ACTIVE' AND m.role IN ('OWNER',stage.role)))
                """, Boolean.class, org));
        if (stranded) throw WorkspaceAccess.conflict("This change would leave a pending request without a reviewer");
    }

    private static NotFoundException invalidInvitation() {
        return new NotFoundException("Invitation unavailable for this account");
    }

    private static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void event(long org, long actor, String action, String detail) {
        db.update("INSERT INTO workspace_events(organization_id,actor_id,action,detail) VALUES (?,?,?,?)", org, actor, action, detail);
    }
}
