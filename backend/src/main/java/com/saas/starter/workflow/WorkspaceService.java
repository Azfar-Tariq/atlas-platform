package com.saas.starter.workflow;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.saas.starter.domain.OrganizationMember.MemberRole;
import com.saas.starter.exception.NotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;
import static com.saas.starter.workflow.Workflow.*;
import static com.saas.starter.domain.OrganizationMember.MemberRole.*;

@Service
@Transactional
public class WorkspaceService {
    public record Template(long id, String title, List<Field> fields, List<MemberRole> stages) {}
    public record Ticket(long id, long definitionId, long requesterId, String requester, String status,
            int stage, Map<String,String> answers, OffsetDateTime createdAt) {}
    public record Event(long id, String actor, Long requestId, String action, String detail, OffsetDateTime createdAt) {}
    public record Member(long id, String name, MemberRole role) {}
    public record Workspace(MemberRole role, List<Template> definitions, List<Ticket> requests,
            List<Event> events, List<Member> members) {}

    private final JdbcTemplate db;
    private final WorkspaceAccess access;
    private final ObjectMapper json;

    public WorkspaceService(JdbcTemplate db, WorkspaceAccess access, ObjectMapper json) {
        this.db = db;
        this.access = access;
        this.json = json;
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Workspace read(long org, long actor) {
        MemberRole role = access.role(org, actor);
        var templates = db.query("SELECT * FROM workflow_definitions WHERE organization_id=? ORDER BY id DESC",
                this::readTemplate, org);
        var tickets = db.query("""
                SELECT r.*, u.first_name, u.last_name FROM workflow_requests r JOIN users u ON u.id=r.requester_id
                WHERE r.organization_id=? ORDER BY r.id DESC
                """, (rs,i) -> new Ticket(rs.getLong("id"),rs.getLong("definition_id"),rs.getLong("requester_id"),
                        rs.getString("first_name")+" "+rs.getString("last_name"),rs.getString("status"),
                        rs.getInt("stage"),decode(rs.getString("answers"),new TypeReference<>() {}),
                        rs.getObject("created_at",OffsetDateTime.class)), org);
        var events = db.query("""
                SELECT e.*, u.first_name, u.last_name FROM workspace_events e JOIN users u ON u.id=e.actor_id
                WHERE e.organization_id=? ORDER BY e.id DESC LIMIT 100
                """, (rs,i) -> new Event(rs.getLong("id"),rs.getString("first_name")+" "+rs.getString("last_name"),
                        rs.getObject("request_id",Long.class),rs.getString("action"),rs.getString("detail"),
                        rs.getObject("created_at",OffsetDateTime.class)), org);
        var members = db.query("""
                SELECT u.id,u.first_name,u.last_name,m.role FROM organization_members m JOIN users u ON u.id=m.user_id
                WHERE m.organization_id=? AND m.status='ACTIVE' AND u.status='ACTIVE' ORDER BY u.first_name,u.id
                """, (rs,i) -> new Member(rs.getLong("id"),rs.getString("first_name")+" "+rs.getString("last_name"),
                        MemberRole.valueOf(rs.getString("role"))), org);
        return new Workspace(role, templates, tickets, events, members);
    }

    public long publish(long org, long actor, Definition definition) {
        MemberRole role = access.role(org, actor);
        if (role != OWNER && role != ADMIN) throw WorkspaceAccess.forbidden("An administrator must publish workflows");
        definition.validate();
        long id = db.queryForObject("""
                INSERT INTO workflow_definitions(organization_id,title,fields,stages)
                VALUES (?,?,CAST(? AS jsonb),CAST(? AS jsonb)) RETURNING id
                """, Long.class, org, definition.title().strip(), encode(definition.fields()), encode(definition.stages()));
        event(org, actor, null, "WORKFLOW_PUBLISHED", definition.title().strip()+" (#"+id+")");
        return id;
    }

    public long submit(long org, long actor, Submission input) {
        if (access.role(org,actor) == VIEWER) throw WorkspaceAccess.forbidden("A viewer cannot submit requests");
        var definition = db.query("SELECT * FROM workflow_definitions WHERE organization_id=? AND id=?",
                this::readTemplate, org, input.definitionId()).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Workflow not found"));
        validateAnswers(definition.fields(), input.answers());
        String answers = encode(input.answers());
        var inserted = db.queryForList("""
                INSERT INTO workflow_requests(organization_id,definition_id,requester_id,submission_key,answers)
                VALUES (?,?,?,?,CAST(? AS jsonb)) ON CONFLICT (organization_id,requester_id,submission_key)
                DO NOTHING RETURNING id
                """, Long.class, org, input.definitionId(), actor, input.submissionKey(), answers);
        if (inserted.isEmpty()) {
            return db.queryForList("""
                    SELECT id FROM workflow_requests WHERE organization_id=? AND requester_id=? AND submission_key=?
                    AND definition_id=? AND answers=CAST(? AS jsonb)
                    """, Long.class, org, actor, input.submissionKey(), input.definitionId(), answers).stream().findFirst()
                    .orElseThrow(() -> WorkspaceAccess.conflict("Submission key already used for different answers"));
        }
        var reviewers = db.queryForList("""
                SELECT DISTINCT m.role FROM organization_members m JOIN users u ON u.id=m.user_id
                WHERE m.organization_id=? AND m.user_id<>? AND m.status='ACTIVE' AND u.status='ACTIVE'
                  AND m.role IN ('OWNER','ADMIN')
                """, String.class, org, actor);
        if (!reviewers.contains("OWNER") && (!reviewers.contains("ADMIN") || definition.stages().contains(OWNER))) {
            throw WorkspaceAccess.conflict("Each approval stage needs an eligible reviewer other than the requester");
        }
        long id = inserted.get(0);
        event(org, actor, id, "SUBMITTED", "Sent for approval");
        return id;
    }

    public long review(long org, long actor, long request, Review review) {
        MemberRole role = access.role(org,actor);
        Transition next = db.query("""
                SELECT r.status,r.stage,r.requester_id,d.stages FROM workflow_requests r JOIN workflow_definitions d
                  ON d.organization_id=r.organization_id AND d.id=r.definition_id
                WHERE r.organization_id=? AND r.id=? FOR UPDATE OF r
                """, (rs,i) -> decide(rs.getString("status"), rs.getInt("stage"),
                        decode(rs.getString("stages"),new TypeReference<>() {}),role,actor==rs.getLong("requester_id"),review),
                org, request).stream().findFirst().orElseThrow(() -> new NotFoundException("Request not found"));
        db.update("UPDATE workflow_requests SET status=?,stage=? WHERE organization_id=? AND id=?",
                next.status(),next.stage(),org,request);
        String detail = "Stage "+(review.stage()+1);
        if (!review.note().isBlank()) detail += " · "+review.note().strip();
        event(org,actor,request,next.event(),detail);
        return request;
    }

    private Template readTemplate(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Template(rs.getLong("id"),rs.getString("title"),
                decode(rs.getString("fields"),new TypeReference<>() {}),
                decode(rs.getString("stages"),new TypeReference<>() {}));
    }

    private void event(long org,long actor,Long request,String action,String detail) {
        db.update("INSERT INTO workspace_events(organization_id,actor_id,request_id,action,detail) VALUES(?,?,?,?,?)",
                org,actor,request,action,detail);
    }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JacksonException ex) { throw new IllegalStateException("Cannot serialize workflow data",ex); }
    }
    private <T> T decode(String value, TypeReference<T> type) {
        try { return json.readValue(value,type); }
        catch (JacksonException ex) { throw new IllegalStateException("Invalid stored workflow data",ex); }
    }
}
