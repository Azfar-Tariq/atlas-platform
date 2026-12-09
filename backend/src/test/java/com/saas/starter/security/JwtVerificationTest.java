package com.saas.starter.security;

import com.saas.starter.domain.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class JwtVerificationTest {

    @Test
    public void testTokenGenerationAndDecoding() throws Exception {

        // 1. Setup
        // Using a key that is long enough for HMAC-SHA algorithms (>= 256 bits)
        String secret = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
        long expirationMs = 3600000;

        JwtTokenProvider tokenProvider = new JwtTokenProvider();

        // Inject private fields since we are not using Spring Context for this unit test
        setField(tokenProvider, "jwtSecret", secret);
        setField(tokenProvider, "accessTokenExpirationMs", expirationMs);

        // Create dummy user
        User user = new User();
        user.setId(100L);
        user.setEmail("test-user@example.com");

        Long expectedOrganizationId = 999L;

        // 2. Execute
        String token = tokenProvider.generateAccessToken(user, expectedOrganizationId, 15L);

        // 3. Verify
        // Manually parse to confirm
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();


        Long extractedOrgId = claims.get("organizationId", Long.class);

        assertNotNull(extractedOrgId, "OrganizationId claim should not be null");
        assertEquals(expectedOrganizationId, extractedOrgId, "OrganizationId should match the input");
        assertEquals("test-user@example.com", claims.get("email"));
        assertEquals("100", claims.getSubject());

        // Also verify using the provider method itself, which is what the app uses
        assertEquals(15L, tokenProvider.identity(token).sessionId());
        Long providerExtractedId = tokenProvider.identity(token).organizationId();
        assertEquals(expectedOrganizationId, providerExtractedId, "Provider method should also extract correct ID");

    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
