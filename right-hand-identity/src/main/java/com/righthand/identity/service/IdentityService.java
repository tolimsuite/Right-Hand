package com.righthand.identity.service;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.infrastructure.persistence.IdentityUserEntity;
import com.righthand.identity.infrastructure.persistence.IdentityUserRepository;
import com.righthand.identity.security.IdentityProperties;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.UnauthorizedException;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class IdentityService {
    private final IdentityUserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final IdentityProperties properties;
    private final Clock clock;

    public IdentityService(
            IdentityUserRepository userRepository,
            JdbcTemplate jdbcTemplate,
            IdentityProperties properties,
            Clock clock) {
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public LocalPrincipal resolvePrincipal(Jwt jwt) {
        String issuer = jwt.getIssuer() == null ? jwt.getClaimAsString("iss") : jwt.getIssuer().toString();
        String subject = jwt.getSubject();
        if (!StringUtils.hasText(issuer) || !StringUtils.hasText(subject)) {
            throw new UnauthorizedException("INVALID_IDENTITY_TOKEN", "Token is missing issuer or subject.");
        }
        String username = firstText(
                jwt.getClaimAsString("preferred_username"),
                jwt.getClaimAsString("name"),
                subject);
        String email = jwt.getClaimAsString("email");
        String avatarUrl = jwt.getClaimAsString("picture");
        Instant now = clock.instant();
        IdentityUserEntity user = userRepository.findByIssuerAndSubject(issuer, subject).orElse(null);
        if (user == null) {
            user = userRepository.save(new IdentityUserEntity(issuer, subject, username, email, avatarUrl, now));
            assignInitialRole(user.getId(), subject);
        }
        user.syncProfile(username, email, avatarUrl, now);

        if ("DISABLED".equals(user.getStatus())) {
            throw new ForbiddenException("IDENTITY_USER_DISABLED", "User account is disabled.");
        }

        List<String> roles = loadRoles(user.getId());
        Set<String> permissions = new LinkedHashSet<>(loadPermissions(user.getId()));
        return new LocalPrincipal(
                Objects.requireNonNull(user.getId()),
                issuer,
                subject,
                user.getUsername(),
                user.getEmail(),
                new LinkedHashSet<>(roles),
                permissions);
    }

    @Transactional
    public LocalPrincipal currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new UnauthorizedException("UNAUTHORIZED", "Authentication is required.");
        }
        return resolvePrincipal(jwt);
    }

    @Transactional(readOnly = true)
    public boolean userExists(long userId) {
        return userRepository.existsById(userId);
    }

    private void assignInitialRole(long userId, String subject) {
        String roleCode = properties.isBootstrapAdminSubject(subject) ? "ADMIN" : "USER";
        Long roleId = jdbcTemplate.queryForObject(
                "select id from rh_identity_role where code = ?", Long.class, roleCode);
        if (roleId == null) {
            throw new IllegalStateException("Identity role is missing: " + roleCode);
        }
        jdbcTemplate.update(
                "insert into rh_identity_user_role (user_id, role_id) values (?, ?)", userId, roleId);
    }

    private List<String> loadRoles(long userId) {
        return jdbcTemplate.queryForList(
                "select r.code from rh_identity_role r join rh_identity_user_role ur on ur.role_id = r.id where ur.user_id = ?",
                String.class,
                userId);
    }

    private List<String> loadPermissions(long userId) {
        return jdbcTemplate.queryForList(
                "select distinct p.code from rh_identity_permission p join rh_identity_role_permission rp on rp.permission_id = p.id join rh_identity_user_role ur on ur.role_id = rp.role_id where ur.user_id = ?",
                String.class,
                userId);
    }

    private static String firstText(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return "";
    }
}