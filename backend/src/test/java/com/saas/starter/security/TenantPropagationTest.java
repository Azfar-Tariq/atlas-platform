package com.saas.starter.security;

import com.saas.starter.domain.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

public class TenantPropagationTest {

    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Mock
    private JwtTokenProvider tokenProvider;

    @Mock
    private CustomUserDetailsService userDetailsService;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private FilterChain filterChain;

    @Mock
    private UserDetails userDetails;

    private AutoCloseable mocks;

    @BeforeEach
    public void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        jwtAuthenticationFilter = new JwtAuthenticationFilter(tokenProvider, userDetailsService);
        TenantContext.clear(); // Ensure clean state
    }

    @AfterEach
    public void tearDown() throws Exception {
        TenantContext.clear();
        mocks.close();
    }

    @Test
    public void testTenantContextPropagationAndCleanup() throws ServletException, IOException {
        String token = "validr.test.token";
        Long expectedOrgId = 555L;
        Long userId = 1L;

        // Mock request headers
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);

        // Mock token validation and extraction
        when(tokenProvider.identity(token)).thenReturn(new JwtTokenProvider.Identity(userId, expectedOrgId, 3L));
        when(userDetailsService.loadSessionUser(3L, userId)).thenReturn(userDetails);
        when(userDetails.getAuthorities()).thenReturn(Collections.emptyList());

        // Define verify action inside filter chain
        doAnswer(invocation -> {
            // This runs "inside" the filter, so TenantContext should be set here
            Long currentOrgId = TenantContext.getOrganizationId();
            System.out.println("Inside FilterChain - OrganizationID: " + currentOrgId);

            assertNotNull(currentOrgId, "OrganizationId should be set in TenantContext during request");
            assertEquals(expectedOrgId, currentOrgId, "OrganizationId in TenantContext does not match token");
            return null;
        }).when(filterChain).doFilter(any(HttpServletRequest.class), any(HttpServletResponse.class));

        // Execute Filter
        jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

        // Check cleanup AFTER filter execution
        Long afterOrgId = TenantContext.getOrganizationId();
        System.out.println("After FilterChain - OrganizationID: " + afterOrgId);

        assertNull(afterOrgId, "TenantContext should be cleared after request");

        // Verify mocks were called
        verify(tokenProvider).identity(token);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    public void testTenantContextNotSetForInvalidToken() throws ServletException, IOException {
        String token = "invalid.token";

        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(tokenProvider.identity(token)).thenThrow(new io.jsonwebtoken.JwtException("Invalid test token"));

        doAnswer(invocation -> {
             Long currentOrgId = TenantContext.getOrganizationId();
             assertNull(currentOrgId, "TenantContext should NOT be set for invalid token");
             return null;
        }).when(filterChain).doFilter(any(HttpServletRequest.class), any(HttpServletResponse.class));

        jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

        assertNull(TenantContext.getOrganizationId(), "TenantContext should be null after request");
    }
}
