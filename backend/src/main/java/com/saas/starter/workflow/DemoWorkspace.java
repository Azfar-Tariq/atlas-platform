package com.saas.starter.workflow;

import com.saas.starter.dto.UserDto;
import com.saas.starter.dto.RegisterRequest;
import com.saas.starter.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static com.saas.starter.domain.OrganizationMember.MemberRole.*;
import static com.saas.starter.workflow.Workflow.*;

/** Opt-in local sample. Roll back the entire dataset if initialization fails. */
@Component
@Profile("demo")
public class DemoWorkspace implements CommandLineRunner {
    private final AuthService auth;
    private final WorkspaceService service;
    private final JdbcTemplate db;
    private final String password;

    public DemoWorkspace(AuthService auth, WorkspaceService service, JdbcTemplate db,
            @Value("${ATLAS_DEMO_PASSWORD}") String password) {
        this.auth=auth;
        this.service=service;
        this.db=db;
        this.password=password;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (password.length()<12) throw new IllegalStateException("Set ATLAS_DEMO_PASSWORD to at least 12 characters");
        db.execute("SELECT pg_advisory_xact_lock(48193012)");
        if (Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM workspace_events WHERE action='DEMO_READY')",Boolean.class))) return;
        var owner = account("mara@northline.example","Mara","Chen","Northline Operations");
        var member = account("eli@fieldwork.example","Eli","Grant","Fieldwork Studio");
        long org = owner.getOrganizations().get(0).getOrganizationId();
        // Both accounts belong to the opt-in demo fixture.
        db.update("INSERT INTO organization_members(organization_id,user_id,role) VALUES (?,?,'MEMBER')", org, member.getId());
        var form = new Definition("Equipment purchase",List.of(new Field("Item",FieldType.TEXT,true),
                new Field("Estimated cost",FieldType.NUMBER,true),new Field("Needed by",FieldType.DATE,false)),List.of(ADMIN));
        long definition = service.publish(org,owner.getId(),form);
        service.submit(org,member.getId(),new Submission(definition,UUID.randomUUID(),Map.of("Item","Warehouse label printer","Estimated cost","380")));
        long completed = service.submit(org,member.getId(),new Submission(definition,UUID.randomUUID(),Map.of("Item","Replacement monitor","Estimated cost","215")));
        service.review(org,owner.getId(),completed,new Review(Decision.APPROVE,0,"Within the equipment budget"));
        db.update("INSERT INTO workspace_events(organization_id,actor_id,action,detail) VALUES (?,?,'DEMO_READY',?)",
                org,owner.getId(),"Sample workspace initialized");
    }

    private UserDto account(String email,String first,String last,String organization) {
        RegisterRequest input = new RegisterRequest();
        input.setEmail(email);
        input.setFirstName(first);
        input.setLastName(last);
        input.setPassword(password);
        input.setOrganizationName(organization);
        return auth.register(input, null).response().user();
    }
}
