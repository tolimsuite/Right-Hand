package com.righthand.identity.service;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.infrastructure.persistence.IdentityUserEntity;
import com.righthand.identity.infrastructure.persistence.IdentityUserRepository;
import com.righthand.identity.security.LocalOidcUser;
import com.righthand.identity.security.IdentityProperties;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.UnauthorizedException;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.ClaimAccessor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class IdentityService {
    private static final String USER_TYPE_CLAIM = "user_type";
    private static final String DEFAULT_USER_TYPE = "user";
    private static final Set<String> SUPPORTED_USER_TYPES = Set.of("user", "admin");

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
    public LocalPrincipal resolvePrincipal(ClaimAccessor token) {
        String issuer = token.getClaimAsString("iss");
        String subject = token.getClaimAsString("sub");
        if (!StringUtils.hasText(issuer) || !StringUtils.hasText(subject)) {
            throw new UnauthorizedException("INVALID_IDENTITY_TOKEN", "Token is missing issuer or subject.");
        }
        String username = firstText(
                token.getClaimAsString("preferred_username"),
                token.getClaimAsString("name"),
                subject);
        String email = token.getClaimAsString("email");
        String avatarUrl = token.getClaimAsString("picture");
        String claimedUserType = readUserType(token);
        Instant now = clock.instant();
        IdentityUserEntity user = userRepository.findByIssuerAndSubject(issuer, subject).orElse(null);
        if (user == null && StringUtils.hasText(username)) {
            List<IdentityUserEntity> matches =
                    userRepository.findByIssuerAndUsernameOrderByIdAsc(issuer, username);
            if (matches.size() > 1) {
                throw new UnauthorizedException(
                        "INVALID_IDENTITY_TOKEN", "Token identity matches more than one local user.");
            }
            if (matches.size() == 1) {
                user = matches.get(0);
            }
        }
        if (user == null) {
            String initialUserType = claimedUserType == null ? DEFAULT_USER_TYPE : claimedUserType;
            user = userRepository.save(new IdentityUserEntity(
                    issuer, subject, username, email, avatarUrl, initialUserType, now));
            assignInitialRole(user.getId(), subject);
        }
        String userType = claimedUserType == null ? user.getUserType() : claimedUserType;
        user.syncProfile(username, email, avatarUrl, userType, now);

        if ("DISABLED".equals(user.getStatus())) {
            throw new ForbiddenException("IDENTITY_USER_DISABLED", "User account is disabled.");
        }

        List<String> roles = loadRoles(user.getId());
        Set<String> permissions = new LinkedHashSet<>(loadPermissions(user.getId()));
        if ("admin".equals(user.getUserType())) {
            permissions.addAll(loadMgtRolePermissions());
        }
        return new LocalPrincipal(
                Objects.requireNonNull(user.getId()),
                issuer,
                user.getSubject(),
                user.getUsername(),
                user.getEmail(),
                user.getUserType(),
                new LinkedHashSet<>(roles),
                permissions);
    }

    private static String readUserType(ClaimAccessor token) {
        String raw = token.getClaimAsString(USER_TYPE_CLAIM);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!SUPPORTED_USER_TYPES.contains(normalized)) {
            throw new UnauthorizedException(
                    "INVALID_IDENTITY_TOKEN", "Token contains an invalid user_type claim.");
        }
        return normalized;
    }

    @Transactional
    public LocalPrincipal currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof LocalOidcUser oidcUser)) {
            throw new UnauthorizedException("UNAUTHORIZED", "Authentication is required.");
        }
        return resolvePrincipal(oidcUser.getIdToken());
    }

    @Transactional(readOnly = true)
    public boolean userExists(long userId) {
        return userRepository.existsById(userId);
    }

    private void assignInitialRole(long userId, String subject) {
        String roleCode = properties.isBootstrapMgtSubject(subject) ? "MGT" : "USER";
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

    private List<String> loadMgtRolePermissions() {
        return jdbcTemplate.queryForList(
                "select distinct p.code from rh_identity_permission p join rh_identity_role_permission rp on rp.permission_id = p.id join rh_identity_role r on r.id = rp.role_id where r.code = ?",
                String.class,
                "MGT");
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
