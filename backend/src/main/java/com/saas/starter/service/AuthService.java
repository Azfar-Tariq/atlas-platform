package com.saas.starter.service;

import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.saas.starter.domain.Organization;
import com.saas.starter.domain.OrganizationMember;
import com.saas.starter.domain.RefreshToken;
import com.saas.starter.domain.User;
import com.saas.starter.dto.AuthRequest;
import com.saas.starter.dto.AuthResponse;
import com.saas.starter.dto.RegisterRequest;
import com.saas.starter.dto.UserDto;
import com.saas.starter.exception.BadRequestException;
import com.saas.starter.exception.UnauthorizedException;
import com.saas.starter.repository.OrganizationMemberRepository;
import com.saas.starter.repository.OrganizationRepository;
import com.saas.starter.repository.RefreshTokenRepository;
import com.saas.starter.repository.UserRepository;
import com.saas.starter.security.JwtTokenProvider;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public IssuedSession register(RegisterRequest request, String previousCookie) {
        if (exceedsBcryptLimit(request.getPassword())) {
            throw new BadRequestException("Password must fit within 72 UTF-8 bytes");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        User user = new User();
        user.setEmail(request.getEmail());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setStatus(User.UserStatus.ACTIVE);
        user = userRepository.save(user);

        String name = request.getOrganizationName();
        if (name == null || name.isBlank()) name = request.getFirstName() + "'s workspace";
        Organization organization = createOrganization(name.strip());
        OrganizationMember membership = createMembership(organization, user, OrganizationMember.MemberRole.OWNER);
        user.getMemberships().add(membership);
        logout(previousCookie);
        return startSession(user, membership);
    }

    @Transactional
    public IssuedSession login(AuthRequest request, String previousCookie) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (exceedsBcryptLimit(request.getPassword()) ||
                !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid credentials");
        }

        if (user.getStatus() != User.UserStatus.ACTIVE) {
            throw new UnauthorizedException("Account is not active");
        }

        OrganizationMember membership = defaultMembership(user);

        logout(previousCookie);
        return startSession(user, membership);
    }

    public record IssuedSession(AuthResponse response, String cookieValue) {}
    public static final int SESSION_DAYS = 30;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern LEGACY = Pattern.compile("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}");
    private static final Pattern COOKIE = Pattern.compile("[A-Za-z0-9_-]{43}\\.[A-Za-z0-9_-]{43}");

    @Transactional
    public IssuedSession refresh(String cookie, String legacy) {
        String credential;
        if (cookie != null && COOKIE.matcher(cookie).matches()) {
            credential = cookie;
        } else if (cookie == null && legacy != null && LEGACY.matcher(legacy).matches()) {
            credential = legacy;
        } else {
            throw new UnauthorizedException("Session unavailable");
        }
        RefreshToken session = refreshTokenRepository.findByTokenHash(hash(credential))
                .orElseThrow(() -> new UnauthorizedException("Session unavailable"));
        User user = session.getUser();
        if (session.isExpired() || user.getStatus() != User.UserStatus.ACTIVE)
            throw new UnauthorizedException("Session unavailable");

        String key = logoutKey(credential);
        if (cookie == null) {
            key = randomSecret();
            session.setLogoutKeyHash(hash(key));
        }
        return rotate(session, defaultMembership(user), key);
    }

    @Transactional
    public void logout(String cookie) {
        if (cookie != null && COOKIE.matcher(cookie).matches())
            refreshTokenRepository.revokeSession(hash(logoutKey(cookie)));
    }

    private static String logoutKey(String credential) {
        int separator = credential.indexOf('.');
        return separator < 0 ? credential : credential.substring(0, separator);
    }

    private static String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private boolean exceedsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > 72;
    }

    private OrganizationMember defaultMembership(User user) {
        return memberRepository.defaultActiveMembership(user.getId()).orElse(null);
    }

    private IssuedSession startSession(User user, OrganizationMember membership) {
        RefreshToken session = new RefreshToken();
        session.setUser(user);
        String key = randomSecret();
        session.setLogoutKeyHash(hash(key));
        return rotate(session, membership, key);
    }

    private IssuedSession rotate(RefreshToken session, OrganizationMember membership, String key) {
        // Only the full, current credential can renew. Its stable random prefix can revoke this session.
        String credential = key + "." + randomSecret();
        session.setTokenHash(hash(credential));
        session.setExpiresAt(LocalDateTime.now().plusDays(SESSION_DAYS));
        session = refreshTokenRepository.save(session);
        User user = session.getUser();
        String access = jwtTokenProvider.generateAccessToken(user, membership == null ? null : membership.getOrganization().getId(), session.getId());
        return new IssuedSession(new AuthResponse(access, "Bearer", jwtTokenProvider.getAccessTokenValidityInSeconds(),
                session.getId(), UserDto.fromEntity(user)), credential);
    }

    private Organization createOrganization(String name) {
        String slug = generateSlug(name);

        Organization organization = new Organization();
        organization.setName(name);
        organization.setSlug(slug);
        organization.setStatus(Organization.OrganizationStatus.ACTIVE);
        return organizationRepository.save(organization);
    }

    private OrganizationMember createMembership(Organization organization, User user, OrganizationMember.MemberRole role) {
        OrganizationMember member = new OrganizationMember();
        member.setOrganization(organization);
        member.setUser(user);
        member.setRole(role);
        member.setStatus(OrganizationMember.MemberStatus.ACTIVE);
        return memberRepository.save(member);
    }

    private String generateSlug(String name) {
        String baseSlug = name.toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");

        if (baseSlug.isEmpty()) baseSlug = "workspace";
        baseSlug = baseSlug.substring(0, Math.min(85, baseSlug.length()));
        String slug = baseSlug;
        int counter = 1;
        while (organizationRepository.existsBySlug(slug)) {
            slug = baseSlug + "-" + counter++;
        }
        return slug;
    }
}
