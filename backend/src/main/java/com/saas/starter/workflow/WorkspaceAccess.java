package com.saas.starter.workflow;

import com.saas.starter.domain.OrganizationMember.MemberRole;
import com.saas.starter.exception.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Component
public class WorkspaceAccess {
    private final JdbcTemplate db;
    public WorkspaceAccess(JdbcTemplate db) { this.db = db; }

    // Take the organization lock first in every writer, including submission and review.
    public void lockOrganization(long org, boolean exclusive) {
        String lock = exclusive ? " FOR UPDATE" : " FOR SHARE";
        if (db.queryForList("SELECT id FROM organizations WHERE id=? AND status='ACTIVE'" + lock, Long.class, org).isEmpty())
            throw new NotFoundException("Workspace not found");
    }

    public MemberRole role(long org, long actor) {
        String query = """
            SELECT m.role FROM organization_members m
            JOIN organizations o ON o.id=m.organization_id JOIN users u ON u.id=m.user_id
            WHERE m.organization_id=? AND m.user_id=? AND m.status='ACTIVE'
              AND o.status='ACTIVE' AND u.status='ACTIVE'
            """;
        // A suspension or role change must serialize with a command using that membership.
        if (!TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            lockOrganization(org, false);
            query += " FOR SHARE OF m, u";
        }
        return db.queryForList(query, String.class, org, actor).stream().findFirst().map(MemberRole::valueOf)
            .orElseThrow(() -> new NotFoundException("Workspace not found"));
    }
    static ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }
    static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
