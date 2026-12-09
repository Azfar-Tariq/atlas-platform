package com.saas.starter.security;

import com.saas.starter.repository.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties={
        "spring.datasource.url=${ATLAS_TEST_DB_URL}", "spring.datasource.username=${ATLAS_TEST_DB_USER}",
        "spring.datasource.password=${ATLAS_TEST_DB_PASSWORD}", "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true", "spring.jpa.show-sql=false"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="ATLAS_TEST_DB_URL", matches=".+")
class RegistrationIntegrationTest {
    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @MockitoSpyBean PasswordEncoder passwords;
    @MockitoSpyBean OrganizationRepository organizations;

    @Test void oversizedFieldsReturnValidationErrorsWithoutWritingOrReplacingTheCurrentSession() throws Exception {
        var existing = register(input(), 200);
        var before = rowCounts();
        String longEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63);
        assertEquals(256, longEmail.length());
        for (var oversized : Map.of("email", longEmail, "firstName", "a".repeat(101),
                "lastName", "a".repeat(101), "organizationName", "a".repeat(256)).entrySet()) {
            var body = input();
            body.put(oversized.getKey(), oversized.getValue());
            var response = http.perform(post("/api/v1/auth/register").contentType("application/json")
                    .cookie(existing.getCookie("atlas_refresh")).content(json.writeValueAsBytes(body)))
                    .andExpect(status().isBadRequest()).andReturn().getResponse();
            var error = json.readTree(response.getContentAsByteArray());
            assertEquals(4, error.size());
            assertEquals(400, error.get("status").asInt());
            assertEquals("Validation failed", error.get("message").asString());
            assertTrue(error.hasNonNull("timestamp"));
            assertTrue(error.get("errors").has(oversized.getKey()));
            assertNull(response.getHeader("Set-Cookie"));
        }
        assertEquals(before, rowCounts());
        assertAuthenticated(existing);
    }

    @Test void databaseLengthBoundariesAndDefaultWorkspaceKeepSuccessfulAuthContracts() throws Exception {
        var body = input();
        // A valid address at the database limit, with local/domain labels individually within their limits.
        String email = UUID.randomUUID().toString().replace("-", "") + "a".repeat(32)
                + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(62);
        assertEquals(255, email.length());
        body.put("email", email);
        body.put("firstName", "\u00e9".repeat(100));
        body.put("lastName", "l".repeat(100));
        body.put("organizationName", "o".repeat(255));
        var response = register(body, 200);
        var reply = json.readTree(response.getContentAsByteArray());
        assertEquals(5, reply.size());
        assertTrue(reply.hasNonNull("accessToken"));
        assertTrue(reply.hasNonNull("sessionId"));
        assertTrue(reply.get("expiresIn").asLong() > 0);
        assertEquals("Bearer", reply.get("tokenType").asString());
        assertFalse(reply.has("refreshToken"));
        var cookie = response.getCookie("atlas_refresh");
        assertNotNull(cookie);
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.getSecure());
        assertEquals("Strict", cookie.getAttribute("SameSite"));
        assertEquals("/api/v1/auth", cookie.getPath());
        assertEquals(body.get("organizationName"), reply.at("/user/organizations/0/organizationName").asString());
        assertEquals("OWNER", reply.at("/user/organizations/0/role").asString());
        assertEquals("ACTIVE", reply.at("/user/organizations/0/status").asString());
        assertFalse(reply.at("/user/emailVerified").asBoolean());
        assertAuthenticated(response);
        http.perform(post("/api/v1/auth/login").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("email", email, "password", body.get("password")))))
                .andExpect(status().isOk());

        var generated = input();
        generated.put("firstName", "n".repeat(100));
        generated.remove("organizationName");
        var generatedReply = json.readTree(register(generated, 200).getContentAsByteArray());
        assertEquals(generated.get("firstName") + "'s workspace",
                generatedReply.at("/user/organizations/0/organizationName").asString());
    }

    @Test void existingEmailReturnsConflictWithoutChangingTheExistingSession() throws Exception {
        var body = input();
        var existing = register(body, 200);
        var before = rowCounts();
        var response = http.perform(post("/api/v1/auth/register").contentType("application/json")
                .cookie(existing.getCookie("atlas_refresh")).content(json.writeValueAsBytes(body)))
                .andExpect(status().isConflict()).andReturn().getResponse();
        assertConflict(response, "Email already registered");
        assertEquals(before, rowCounts());
        assertAuthenticated(existing);
    }

    @Test void concurrentEmailRegistrationsReachTheUniqueConstraintAndRollBackTheLoser() throws Exception {
        var left = input();
        var right = input();
        right.put("email", left.get("email"));
        right.put("password", left.get("password"));
        var barrier = new CyclicBarrier(2);
        // Both requests have completed the email pre-check before either can insert.
        doAnswer(call -> {
            barrier.await(15, TimeUnit.SECONDS);
            return call.callRealMethod();
        }).when(passwords).encode(left.get("password"));
        var before = rowCounts();
        var pair = concurrently(left, right);
        assertEquals(List.of(200, 409), pair.stream().map(MockHttpServletResponse::getStatus).sorted().toList());
        assertConflict(pair.stream().filter(r -> r.getStatus() == 409).findFirst().orElseThrow(), "Email already registered");
        assertOneRegistrationAdded(before);
        assertEquals(1, db.queryForObject("SELECT count(*) FROM users WHERE email=?", Integer.class, left.get("email")));
        assertAuthenticated(pair.stream().filter(r -> r.getStatus() == 200).findFirst().orElseThrow());
    }

    @Test void concurrentSlugRegistrationsReturnConflictThenAllowACleanRetryWithASuffix() throws Exception {
        var left = input();
        var right = input();
        right.put("organizationName", left.get("organizationName"));
        String slug = left.get("organizationName");
        var barrier = new CyclicBarrier(2);
        // Force both real availability queries to complete before either organization insert.
        doAnswer(call -> {
            boolean exists = organizations.findBySlug(slug).isPresent();
            barrier.await(15, TimeUnit.SECONDS);
            return exists;
        }).when(organizations).existsBySlug(slug);
        var before = rowCounts();
        var pair = concurrently(left, right);
        assertEquals(List.of(200, 409), pair.stream().map(MockHttpServletResponse::getStatus).sorted().toList());
        int loser = pair.get(0).getStatus() == 409 ? 0 : 1;
        assertConflict(pair.get(loser), "Organization address already registered. Retry registration.");
        assertOneRegistrationAdded(before);
        var losingInput = loser == 0 ? left : right;
        assertEquals(0, db.queryForObject("SELECT count(*) FROM users WHERE email=?", Integer.class, losingInput.get("email")));

        doAnswer(call -> organizations.findBySlug(slug).isPresent()).when(organizations).existsBySlug(slug);
        var retried = register(losingInput, 200);
        var retryBody = json.readTree(retried.getContentAsByteArray());
        assertEquals(slug + "-1", retryBody.at("/user/organizations/0/organizationSlug").asString());
        assertAuthenticated(retried);
        var winner = json.readTree(pair.get(1 - loser).getContentAsByteArray());
        http.perform(get("/api/v1/workspaces/" + winner.at("/user/organizations/0/organizationId").asLong())
                .header("Authorization", "Bearer " + retryBody.get("accessToken").asString()))
                .andExpect(status().isNotFound());
    }

    private Map<String,String> input() {
        return new HashMap<>(Map.of("email", UUID.randomUUID() + "@example.test", "password", UUID.randomUUID().toString(),
                "firstName", "Atlas", "lastName", "Tester", "organizationName", "registration-" + UUID.randomUUID()));
    }

    private MockHttpServletResponse register(Map<String,String> body, int expected) throws Exception {
        return http.perform(post("/api/v1/auth/register").contentType("application/json")
                .content(json.writeValueAsBytes(body))).andExpect(status().is(expected)).andReturn().getResponse();
    }

    private List<MockHttpServletResponse> concurrently(Map<String,String> left, Map<String,String> right) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<MockHttpServletResponse> first = () -> registerUnchecked(left);
            Callable<MockHttpServletResponse> second = () -> registerUnchecked(right);
            var results = executor.invokeAll(List.of(first, second), 30, TimeUnit.SECONDS);
            return List.of(results.get(0).get(), results.get(1).get());
        } finally {
            executor.shutdownNow();
        }
    }

    private MockHttpServletResponse registerUnchecked(Map<String,String> body) throws Exception {
        return http.perform(post("/api/v1/auth/register").contentType("application/json")
                .content(json.writeValueAsBytes(body))).andReturn().getResponse();
    }

    private void assertConflict(MockHttpServletResponse response, String message) throws Exception {
        JsonNode error = json.readTree(response.getContentAsByteArray());
        assertEquals(3, error.size());
        assertEquals(409, error.get("status").asInt());
        assertEquals(message, error.get("message").asString());
        assertTrue(error.hasNonNull("timestamp"));
        assertNull(response.getHeader("Set-Cookie"));
    }

    private void assertAuthenticated(MockHttpServletResponse registration) throws Exception {
        var body = json.readTree(registration.getContentAsByteArray());
        http.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + body.get("accessToken").asString()))
                .andExpect(status().isOk());
    }

    private Map<String,Long> rowCounts() {
        return Map.of("users", count("users"), "organizations", count("organizations"),
                "organization_members", count("organization_members"), "refresh_tokens", count("refresh_tokens"));
    }

    private long count(String table) { return db.queryForObject("SELECT count(*) FROM " + table, Long.class); }

    private void assertOneRegistrationAdded(Map<String,Long> before) {
        var after = rowCounts();
        before.forEach((table, count) -> assertEquals(count + 1, after.get(table), "Unexpected rows in " + table));
    }
}
