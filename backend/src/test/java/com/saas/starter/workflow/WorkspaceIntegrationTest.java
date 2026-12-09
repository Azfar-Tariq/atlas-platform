package com.saas.starter.workflow;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties={
    "spring.datasource.url=${ATLAS_TEST_DB_URL}", "spring.datasource.username=${ATLAS_TEST_DB_USER}",
    "spring.datasource.password=${ATLAS_TEST_DB_PASSWORD}", "spring.datasource.driver-class-name=org.postgresql.Driver",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true","spring.jpa.show-sql=false"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="ATLAS_TEST_DB_URL",matches=".+")
class WorkspaceIntegrationTest {
    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @org.springframework.test.context.bean.override.mockito.MockitoBean org.springframework.mail.javamail.JavaMailSender mail;
    final Map<String,String> inbox = new HashMap<>();

    @org.junit.jupiter.api.BeforeEach void captureMail() {
        org.mockito.Mockito.doAnswer(call -> {
            org.springframework.mail.SimpleMailMessage letter = call.getArgument(0);
            inbox.put(letter.getTo()[0], letter.getText().split("Invitation code: ")[1].strip());
            return null;
        }).when(mail).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
    }

    record Account(String token,String email,long id,long org) {}

    Account account() throws Exception {
        String email = UUID.randomUUID()+"@example.test";
        JsonNode reply = postJson("/api/v1/auth/register","", Map.of("email",email,"password",UUID.randomUUID().toString(),
                "firstName","Atlas","lastName","Tester","organizationName",UUID.randomUUID().toString()),200);
        return new Account(reply.get("accessToken").asString(),email,reply.at("/user/id").asLong(),
                reply.at("/user/organizations/0/organizationId").asLong());
    }
    JsonNode postJson(String url,String token,Object body,int expected) throws Exception {
        var req=post(url).contentType("application/json").content(json.writeValueAsBytes(body));
        if (!token.isEmpty()) req.header("Authorization","Bearer "+token);
        var result=http.perform(req).andExpect(status().is(expected)).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
    JsonNode getJson(String url,Account user,int expected) throws Exception {
        var response=http.perform(get(url).header("Authorization","Bearer "+user.token())).andExpect(status().is(expected)).andReturn();
        return json.readTree(response.getResponse().getContentAsByteArray());
    }
    String path(Account a) { return "/api/v1/workspaces/"+a.org(); }
    Map<String,Object> template() {
        return Map.of("title","Travel","fields",List.of(Map.of("label","Cost","type","NUMBER","required",true)),
                "stages",List.of("ADMIN","OWNER"));
    }

    String invite(Account owner, Account recipient, String role) throws Exception {
        postJson(path(owner)+"/invitations", owner.token(), Map.of("email",recipient.email(),"role",role),200);
        return Objects.requireNonNull(inbox.get(recipient.email()));
    }
    void accept(Account recipient, String code, int status) throws Exception {
        postJson("/api/v1/invitations/accept",recipient.token(),Map.of("code",code),status);
    }
    void enroll(Account owner, Account recipient, String role) throws Exception {
        accept(recipient, invite(owner,recipient,role),200);
    }
    void remove(Account org, Account actor, long target, int expected) throws Exception {
        http.perform(delete(path(org)+"/members/"+target).header("Authorization","Bearer "+actor.token()))
                .andExpect(status().is(expected));
    }

    @Test void membershipSubmissionDecisionsAndAudit() throws Exception {
        var owner=account();
        var staff=account();
        var outsider=account();
        String url=path(owner);
        enroll(owner,staff,"MEMBER");
        var ownMemberships=getJson("/api/v1/users/me",staff,200).get("organizations");
        assertEquals(2,ownMemberships.size());
        assertEquals(2,getJson("/api/v1/organizations",staff,200).size());
        long definition=postJson(url+"/definitions",owner.token(),template(),200).asLong();
        postJson(url+"/definitions",staff.token(),template(),403);
        postJson(url+"/requests",staff.token(),Map.of("definitionId",definition,"submissionKey",UUID.randomUUID(),"answers",Map.of("Cost","x")),400);
        var input=Map.of("definitionId",definition,"submissionKey",UUID.randomUUID(),"answers",Map.of("Cost","120"));
        long id=postJson(url+"/requests",staff.token(),input,200).asLong();
        assertEquals(id,postJson(url+"/requests",staff.token(),input,200).asLong());
        var approve=Map.of("decision","APPROVE","stage",0,"note","");
        String decide=url+"/requests/"+id+"/decisions";
        postJson(decide,staff.token(),approve,403);
        postJson(decide,outsider.token(),approve,404);
        postJson(path(outsider)+"/requests/"+id+"/decisions",outsider.token(),approve,404);
        postJson(path(outsider)+"/requests",outsider.token(),input,404);
        getJson(url,outsider,404);
        getJson("/api/v1/users/"+staff.id(),outsider,404);
        assertEquals(1,getJson("/api/v1/organizations",outsider,200).size());
        var orgSlug=getJson("/api/v1/organizations",owner,200).get(0).get("slug").asString();
        getJson("/api/v1/organizations/"+orgSlug,outsider,404);
        var competing = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> vote = () -> http.perform(post(decide).header("Authorization","Bearer "+owner.token())
                    .contentType("application/json").content(json.writeValueAsBytes(approve))).andReturn().getResponse().getStatus();
            var results=competing.invokeAll(List.of(vote,vote));
            assertEquals(Set.of(200,409),Set.of(results.get(0).get(),results.get(1).get()));
        } finally { competing.shutdownNow(); }
        postJson(decide,owner.token(),Map.of("decision","REJECT","stage",1,"note",""),400);
        postJson(decide,owner.token(),Map.of("decision","REJECT","stage",1,"note","Budget exhausted"),200);
        postJson(decide,owner.token(),Map.of("decision","APPROVE","stage",1,"note",""),409);
        var workspace=getJson(url,staff,200);
        assertEquals("REJECTED",workspace.at("/requests/0/status").asString());
        assertEquals(6,workspace.get("events").size());
        assertEquals("Stage 2 · Budget exhausted",workspace.at("/events/0/detail").asString());
        assertEquals(0,getJson(path(outsider),outsider,200).get("events").size());
        db.update("UPDATE organization_members SET status='SUSPENDED' WHERE organization_id=? AND user_id=?",owner.org(),staff.id());
        getJson(url,staff,404);
        postJson(url+"/requests",staff.token(),input,404);
    }

    @Test void viewersCannotWriteAndOwnersCannotApproveOwnRequests() throws Exception {
        var owner=account();
        var reviewer=account();
        var viewer=account();
        String url=path(owner);
        enroll(owner,reviewer,"ADMIN");
        enroll(owner,viewer,"VIEWER");
        long definition=postJson(url+"/definitions",reviewer.token(),template(),200).asLong();
        var input=Map.of("definitionId",definition,"submissionKey",UUID.randomUUID(),"answers",Map.of("Cost","7"));
        postJson(url+"/requests",viewer.token(),input,403);
        postJson(url+"/requests",owner.token(),input,409);
        var adminOnly = new HashMap<>(template());
        adminOnly.put("stages",List.of("ADMIN"));
        long adminForm=postJson(url+"/definitions",owner.token(),adminOnly,200).asLong();
        var ownInput=Map.of("definitionId",adminForm,"submissionKey",UUID.randomUUID(),"answers",Map.of("Cost","7"));
        long own=postJson(url+"/requests",owner.token(),ownInput,200).asLong();
        postJson(url+"/requests/"+own+"/decisions",owner.token(),Map.of("decision","APPROVE","stage",0,"note",""),403);
        long id=postJson(url+"/requests",reviewer.token(),input,200).asLong();
        String decide=url+"/requests/"+id+"/decisions";
        for (int stage=0;stage<2;stage++)
            postJson(decide,owner.token(),Map.of("decision","APPROVE","stage",stage,"note",""),200);
        assertEquals("APPROVED",getJson(url,owner,200).at("/requests/0/status").asString());
    }

    @Test void invitationIsBoundToRecipientExpiresAndCanBeConsumedOnce() throws Exception {
        var owner = account();
        var target = account();
        var outsider = account();
        String path = path(owner);
        postJson(path+"/invitations",outsider.token(),Map.of("email",target.email(),"role","ADMIN"),404);
        postJson(path+"/invitations",owner.token(),Map.of("email",target.email(),"role","OWNER"),400);
        postJson(path+"/members",owner.token(),Map.of("email",target.email(),"role","MEMBER"),410);
        String old = invite(owner,target,"ADMIN");
        String code = invite(owner,target,"VIEWER");
        getJson(path,target,404);
        accept(target,old,404);
        accept(outsider,code,404);
        db.update("UPDATE workspace_invitations SET expires_at=now() WHERE organization_id=?",owner.org());
        accept(target,code,404);
        String fresh = invite(owner,target,"MEMBER");
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> consume = () -> http.perform(post("/api/v1/invitations/accept")
                    .header("Authorization","Bearer "+target.token()).contentType("application/json")
                    .content(json.writeValueAsBytes(Map.of("code",fresh)))).andReturn().getResponse().getStatus();
            var pair = executor.invokeAll(List.of(consume,consume));
            assertEquals(Set.of(200,404),Set.of(pair.get(0).get(),pair.get(1).get()));
        } finally { executor.shutdownNow(); }
        assertEquals("MEMBER",getJson(path,target,200).get("role").asString());
        assertTrue(getJson("/api/v1/users/me",target,200).get("emailVerified").asBoolean());
        postJson(path+"/invitations",target.token(),Map.of("email",outsider.email(),"role","ADMIN"),403);
        accept(target,fresh,404);
        remove(owner,target,owner.id(),403);
        remove(owner,outsider,target.id(),404);
        remove(owner,owner,outsider.id(),404);
        remove(owner,owner,target.id(),200);
        getJson(path,target,404);
        getJson(path(target),target,200);
        enroll(owner,target,"VIEWER");
        assertEquals("VIEWER",getJson(path,target,200).get("role").asString());
    }

    @Test void removalSerializesWithSubmissionAndPreservesHistory() throws Exception {
        var owner=account();
        var staff=account();
        enroll(owner,staff,"MEMBER");
        String base=path(owner);
        long definition=postJson(base+"/definitions",owner.token(),template(),200).asLong();
        var body=Map.of("definitionId",definition,"submissionKey",UUID.randomUUID(),"answers",Map.of("Cost","26"));
        long first=postJson(base+"/requests",staff.token(),body,200).asLong();
        var next=new HashMap<>(body);
        next.put("submissionKey",UUID.randomUUID());
        var pool=Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> submit=() -> http.perform(post(base+"/requests")
                    .header("Authorization","Bearer "+staff.token()).contentType("application/json")
                    .content(json.writeValueAsBytes(next))).andReturn().getResponse().getStatus();
            Callable<Integer> revoke=() -> http.perform(delete(base+"/members/"+staff.id())
                    .header("Authorization","Bearer "+owner.token())).andReturn().getResponse().getStatus();
            var pair=pool.invokeAll(List.of(submit,revoke));
            int submitted=pair.get(0).get();
            assertTrue(submitted==200 || submitted==404);
            assertEquals(200,pair.get(1).get());
            assertEquals(submitted==200 ? 2 : 1,getJson(base,owner,200).get("requests").size());
        } finally { pool.shutdownNow(); }
        getJson(base,staff,404);
        postJson(base+"/requests",staff.token(),next,404);
        getJson(path(staff),staff,200);
        postJson(base+"/requests/"+first+"/decisions",owner.token(),Map.of("decision","REJECT","stage",0,"note","Archived"),200);
        assertEquals(1,db.queryForObject("SELECT count(*) FROM workspace_events WHERE organization_id=? AND actor_id=? AND request_id=?",
                Integer.class,owner.org(),staff.id(),first));
    }

    @Test void failedDeliveryKeepsThePreviousInvitationValid() throws Exception {
        var owner=account();
        var target=account();
        String code=invite(owner,target,"MEMBER");
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("Unavailable"))
                .when(mail).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        postJson(path(owner)+"/invitations",owner.token(),Map.of("email",target.email(),"role","ADMIN"),503);
        accept(target,code,200);
        assertEquals("MEMBER",getJson(path(owner),target,200).get("role").asString());
    }

    @Test void transferGuardsFutureStagesAndSerializesOwnershipChanges() throws Exception {
        var owner=account();
        var target=account();
        var outsider=account();
        enroll(owner,target,"MEMBER");
        remove(owner,owner,owner.id(),409);
        String base=path(owner);
        String transfer=base+"/members/"+target.id()+"/ownership";
        postJson(base+"/members/"+outsider.id()+"/ownership",owner.token(),Map.of(),404);
        long definition=postJson(base+"/definitions",owner.token(),template(),200).asLong();
        long id=postJson(base+"/requests",target.token(),Map.of("definitionId",definition,
                "submissionKey",UUID.randomUUID(),"answers",Map.of("Cost","12")),200).asLong();
        postJson(transfer,owner.token(),Map.of(),409);
        assertEquals("OWNER",getJson(base,owner,200).get("role").asString());
        postJson(base+"/requests/"+id+"/decisions",owner.token(),Map.of("decision","REJECT","stage",0,"note","Closed"),200);
        var executor=Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> handoff=() -> http.perform(post(transfer).header("Authorization","Bearer "+owner.token()))
                    .andReturn().getResponse().getStatus();
            var pair=executor.invokeAll(List.of(handoff,handoff));
            assertEquals(Set.of(200,403),Set.of(pair.get(0).get(),pair.get(1).get()));
        } finally { executor.shutdownNow(); }
        assertEquals("OWNER",getJson(base,target,200).get("role").asString());
        assertEquals("ADMIN",getJson(base,owner,200).get("role").asString());
        remove(owner,target,owner.id(),200);
        getJson(base,owner,404);
        assertEquals(1,getJson(base,target,200).get("requests").size());
    }

    @Test void passwordLimitUsesUtf8BytesAndKeepsBoundaryPasswordsUsable() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String boundary = "\u00e9".repeat(36);
        var registration = new HashMap<>(Map.of("email", email, "password", boundary + "x",
                "firstName", "Atlas", "lastName", "Test"));
        postJson("/api/v1/auth/register", "", registration, 400);
        registration.put("password", boundary);
        postJson("/api/v1/auth/register", "", registration, 200);
        postJson("/api/v1/auth/login", "", Map.of("email", email, "password", boundary), 200);
        postJson("/api/v1/auth/login", "", Map.of("email", email, "password", boundary + "x"), 401);
    }

    @Test void expiredSessionAndUntrustedBrowserOrigin() throws Exception {
        var user = account();
        http.perform(options("/api/v1/auth/refresh")
                .header("Origin", "https://other.example.test")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "X-Atlas-Session"))
                .andExpect(status().isForbidden());
        db.update("UPDATE refresh_tokens SET expires_at = CURRENT_TIMESTAMP - interval '1 day' WHERE user_id = ?", user.id());
        http.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + user.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test void cookieRotationLogoutAndSessionIsolation() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        var registration = Map.of("email", email, "password", password, "firstName", "River", "lastName", "Lane");
        var first = http.perform(post("/api/v1/auth/register").contentType("application/json")
                .content(json.writeValueAsBytes(registration))).andExpect(status().isOk()).andReturn().getResponse();
        var body = json.readTree(first.getContentAsByteArray());
        assertEquals("River's workspace", body.at("/user/organizations/0/organizationName").asString());
        assertFalse(body.has("refreshToken"));
        var original = first.getCookie("atlas_refresh");
        assertNotNull(original);
        assertTrue(original.isHttpOnly());
        assertTrue(original.getSecure());
        assertEquals("/api/v1/auth", original.getPath());
        assertEquals("Strict", original.getAttribute("SameSite"));
        long userId = body.at("/user/id").asLong();
        assertEquals(1, db.queryForObject("""
                SELECT count(*) FROM refresh_tokens WHERE user_id = ?
                AND token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')
                """, Integer.class, userId, original.getValue()));

        var sibling = http.perform(post("/api/v1/auth/login").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse();
        var siblingToken = json.readTree(sibling.getContentAsByteArray()).get("accessToken").asString();
        http.perform(post("/api/v1/auth/logout").cookie(original)).andExpect(status().isForbidden());
        http.perform(post("/api/v1/auth/refresh").cookie(original)).andExpect(status().isForbidden());
        http.perform(post("/api/v1/auth/refresh").header("X-Atlas-Session", "1").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("refreshToken", original.getValue()))))
                .andExpect(status().isUnauthorized());

        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<org.springframework.mock.web.MockHttpServletResponse> renew = () -> http.perform(
                    post("/api/v1/auth/refresh").cookie(original).header("X-Atlas-Session", "1")).andReturn().getResponse();
            var attempts = pool.invokeAll(List.of(renew, renew));
            var left = attempts.get(0).get();
            var right = attempts.get(1).get();
            assertEquals(List.of(200, 401), java.util.stream.Stream.of(left, right)
                    .map(r -> r.getStatus()).sorted().toList());
            var rotated = left.getStatus() == 200 ? left : right;
            var nextCookie = rotated.getCookie("atlas_refresh");
            assertNotNull(nextCookie);
            assertFalse(original.getValue().equals(nextCookie.getValue()));
            var cleared = http.perform(post("/api/v1/auth/logout").cookie(original).header("X-Atlas-Session", "1"))
                    .andExpect(status().isNoContent()).andReturn().getResponse().getCookie("atlas_refresh");
            assertNotNull(cleared);
            assertEquals(0, cleared.getMaxAge());
            http.perform(post("/api/v1/auth/refresh").cookie(nextCookie).header("X-Atlas-Session", "1"))
                    .andExpect(status().isUnauthorized());
            for (String access : List.of(body.get("accessToken").asString(),
                    json.readTree(rotated.getContentAsByteArray()).get("accessToken").asString())) {
                http.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + access))
                        .andExpect(status().isUnauthorized());
            }
        } finally {
            pool.shutdownNow();
        }
        http.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + siblingToken))
                .andExpect(status().isOk());
        db.update("UPDATE users SET status='SUSPENDED' WHERE id=?", userId);
        http.perform(post("/api/v1/auth/refresh").cookie(sibling.getCookie("atlas_refresh"))
                .header("X-Atlas-Session", "1")).andExpect(status().isUnauthorized());
        http.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + siblingToken))
                .andExpect(status().isUnauthorized());
    }
}
