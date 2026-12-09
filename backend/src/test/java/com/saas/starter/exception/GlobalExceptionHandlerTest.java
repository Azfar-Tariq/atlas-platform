package com.saas.starter.exception;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {
    private static final String SECRET = "password=private-value token=private-token Authorization=Bearer private";
    private final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach void captureLogs() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach void releaseLogs() {
        logger.detachAppender(logs);
        logs.stop();
    }

    @Test void unexpectedErrorsKeepTheResponseGenericAndLogOnlySafeDiagnostics() throws Exception {
        var failure = new IllegalStateException(SECRET, new SQLException(SECRET));
        failure.addSuppressed(new RuntimeException(SECRET));
        String response = response(failure, 500);
        var body = json.readTree(response);
        assertEquals(3, body.size());
        assertEquals(500, body.get("status").asInt());
        assertEquals("An unexpected error occurred", body.get("message").asString());
        assertTrue(body.hasNonNull("timestamp"));
        assertFalse(response.contains(SECRET));
        assertFalse(response.contains("IllegalStateException"));
        assertFalse(response.contains("stack"));
        assertEquals(1, logs.list.size());
        var event = logs.list.get(0);
        assertEquals("ERROR", event.getLevel().toString());
        assertTrue(event.getFormattedMessage().contains("IllegalStateException"));
        assertTrue(event.getFormattedMessage().contains("SQLException"));
        assertTrue(event.getFormattedMessage().contains("GlobalExceptionHandlerTest"));
        assertFalse(event.getFormattedMessage().contains("private"));
        assertFalse(event.getFormattedMessage().contains("password="));
        assertNull(event.getThrowableProxy(), "Raw throwables can expose sensitive exception messages");
    }

    @Test void knownUniqueConstraintsHaveStableConflictResponsesWithoutSqlDetails() throws Exception {
        for (String constraint : List.of("users_email_key", "organizations_slug_key")) {
            String response = response(violation(constraint, "23505"), 409);
            var body = json.readTree(response);
            assertEquals(3, body.size());
            assertEquals(409, body.get("status").asInt());
            assertEquals(constraint.equals("users_email_key") ? "Email already registered"
                    : "Organization address already registered. Retry registration.", body.get("message").asString());
            assertTrue(body.hasNonNull("timestamp"));
            assertFalse(response.contains(constraint));
            assertFalse(response.contains("private"));
        }
        assertTrue(logs.list.isEmpty(), "Expected registration conflicts are not unexpected server failures");
    }

    @Test void unrelatedIntegrityFailuresRemainServerErrorsWithoutLeakingDriverMessages() throws Exception {
        for (var failure : List.of(violation("another_unique_key", "23505"),
                violation("users_email_key", "23503"), violation(null, "23505"),
                new DataIntegrityViolationException(SECRET, new SQLException(SECRET, "23505")))) {
            var body = json.readTree(response(failure, 500));
            assertEquals("An unexpected error occurred", body.get("message").asString());
        }
        assertEquals(4, logs.list.size());
        for (var event : logs.list) {
            assertFalse(event.getFormattedMessage().contains("private"));
            assertNull(event.getThrowableProxy());
        }
    }

    private DataIntegrityViolationException violation(String constraint, String state) {
        return new DataIntegrityViolationException(SECRET,
                new ConstraintViolationException(SECRET, new SQLException(SECRET, state), constraint));
    }

    private String response(RuntimeException failure, int expected) throws Exception {
        MockMvc http = MockMvcBuilders.standaloneSetup(new FailureController(failure))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        return http.perform(get("/failure")).andExpect(status().is(expected))
                .andReturn().getResponse().getContentAsString();
    }

    @RestController
    static class FailureController {
        private final RuntimeException failure;
        FailureController(RuntimeException failure) { this.failure = failure; }
        @GetMapping("/failure") void fail() { throw failure; }
    }
}
