package com.saas.starter.controller;

import com.saas.starter.dto.AuthRequest;
import com.saas.starter.dto.AuthResponse;
import com.saas.starter.dto.RefreshTokenRequest;
import com.saas.starter.dto.RegisterRequest;
import com.saas.starter.service.AuthService;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private static final String COOKIE = "atlas_refresh";
    private final AuthService auth;
    private final boolean secure;

    public AuthController(AuthService auth, @Value("${app.session.cookie-secure:true}") boolean secure) {
        this.auth = auth;
        this.secure = secure;
    }

    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
            @CookieValue(value = COOKIE, required = false) String previousCookie) {
        return issue(auth.register(request, previousCookie));
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request,
            @CookieValue(value = COOKIE, required = false) String previousCookie) {
        return issue(auth.login(request, previousCookie));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @RequestHeader(value = "X-Atlas-Session", required = false) String intent,
            @CookieValue(value = COOKIE, required = false) String cookie,
            @RequestBody(required = false) RefreshTokenRequest previous) {
        requireSessionHeader(intent);
        return issue(auth.refresh(cookie, previous == null ? null : previous.getRefreshToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(value = "X-Atlas-Session", required = false) String intent,
            @CookieValue(value = COOKIE, required = false) String cookie) {
        requireSessionHeader(intent);
        auth.logout(cookie);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    private void requireSessionHeader(String intent) {
        if (!"1".equals(intent)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Session header required");
        }
    }

    private ResponseEntity<AuthResponse> issue(AuthService.IssuedSession session) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,
                cookie(session.cookieValue(), Duration.ofDays(AuthService.SESSION_DAYS))).body(session.response());
    }

    private String cookie(String value, Duration age) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(secure).sameSite("Strict")
                .path("/api/v1/auth").maxAge(age).build().toString();
    }
}
