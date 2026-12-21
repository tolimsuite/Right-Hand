package cn.tolim.righthand.application.core.tokendance.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.tokendance.client.TokenDancePortalClient;
import cn.tolim.righthand.application.core.tokendance.client.TokenDancePortalException;
import cn.tolim.righthand.application.core.tokendance.client.TokenDancePortalModels;
import cn.tolim.righthand.application.core.tokendance.config.TokenDanceAccountProperties;
import cn.tolim.righthand.application.core.tokendance.credential.ResolvedTokenDanceCredential;
import cn.tolim.righthand.application.core.tokendance.credential.TokenDanceCredentialStore;
import cn.tolim.righthand.application.core.tokendance.domain.TokenDanceCredential;
import cn.tolim.righthand.application.core.tokendance.domain.TokenDanceOAuthAuthorization;
import cn.tolim.righthand.application.core.tokendance.mapper.TokenDanceOAuthAuthorizationMapper;
import cn.tolim.righthand.application.core.tokendance.model.TokenDanceAccountModels;
import cn.tolim.righthand.application.core.tokendance.provider.common.DefaultTokenDanceTransport;
import cn.tolim.righthand.application.core.tokendance.service.ITokenDanceAccountService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenDanceAccountServiceImpl implements ITokenDanceAccountService {
    private static final String PROVIDER_CODE = "tokendance";
    private static final String MODE_CALLBACK = "CALLBACK";
    private static final String MODE_HEADLESS = "HEADLESS";
    private static final String AUTH_PENDING = "PENDING";
    private static final String AUTH_EXCHANGING = "EXCHANGING";
    private static final String AUTH_SUCCEEDED = "SUCCEEDED";
    private static final String AUTH_FAILED = "FAILED";
    private static final String AUTH_EXPIRED = "EXPIRED";
    private static final long AUTHORIZATION_LIFETIME_MILLIS = 10L * 60L * 1000L;
    private static final BigDecimal MICRO_CNY = new BigDecimal("1000000");

    private final IRightHandAiProviderService providerService;
    private final TokenDanceOAuthAuthorizationMapper authorizationMapper;
    private final TokenDanceCredentialStore credentialStore;
    private final TokenDancePortalClient portalClient;
    private final TokenDanceAccountProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<BalanceKey, BalanceCacheEntry> balanceCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<BalanceKey, CompletableFuture<TokenDanceAccountModels.BalanceView>>
            balanceInflight = new ConcurrentHashMap<>();

    @Override
    public TokenDanceAccountModels.AuthorizationView startAuthorization(
            Long providerId,
            Long adminUserId,
            String username,
            TokenDanceAccountModels.AuthorizationStartRequest request) {
        requireProvider(providerId);
        requireAdmin(adminUserId);
        String mode = normalizeMode(request == null ? null : request.getMode());
        String appUrl = DefaultTokenDanceTransport.APP_URL;
        String keyName = StrUtil.blankToDefault(
                request == null ? null : StrUtil.trim(request.getKeyName()), DefaultTokenDanceTransport.KEY_NAME);
        if (keyName.length() > 80 || keyName.chars().anyMatch(Character::isISOControl)) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.1"));
        }
        String authorizationRef = UUID.randomUUID().toString();
        String verifier = randomUrlToken(64);
        String callbackBase = MODE_CALLBACK.equals(mode)
                ? validateCallbackUrl(request == null ? null : request.getCallbackUrl())
                : null;
        Date now = new Date();
        Date expiresAt = new Date(now.getTime() + AUTHORIZATION_LIFETIME_MILLIS);

        TokenDanceOAuthAuthorization authorization = new TokenDanceOAuthAuthorization();
        authorization.setAuthorizationRef(authorizationRef);
        authorization.setProviderId(providerId);
        authorization.setAdminUserId(adminUserId);
        authorization.setAuthorizationMode(mode);
        authorization.setVerifierValue(verifier);
        authorization.setCallbackUrl(callbackBase);
        authorization.setAppUrl(appUrl);
        authorization.setKeyName(keyName);
        authorization.setStatus(AUTH_PENDING);
        authorization.setExpiresAt(expiresAt);
        authorization.setCreateBy(username);
        authorization.setCreateTime(now);
        authorization.setUpdateBy(username);
        authorization.setUpdateTime(now);
        authorizationMapper.insert(authorization);

        TokenDanceAccountModels.AuthorizationView view = authorizationView(authorization);
        view.setAuthorizationUrl(buildAuthorizationUrl(callbackBase, verifier, appUrl, keyName));
        return view;
    }

    @Override
    public TokenDanceAccountModels.AuthorizationView completeAuthorization(
            Long providerId,
            Long adminUserId,
            String username,
            TokenDanceAccountModels.AuthorizationCompleteRequest request) {
        requireProvider(providerId);
        requireAdmin(adminUserId);
        if (request == null || StrUtil.isBlank(request.getAuthorizationRef())) {
            log.info(Messages.get("log.application_core.tokendance.service.impl.token_dance_account_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.2"));
        }
        TokenDanceOAuthAuthorization authorization = findAuthorization(request.getAuthorizationRef());
        if (authorization == null
                || !Objects.equals(providerId, authorization.getProviderId())
                || !Objects.equals(adminUserId, authorization.getAdminUserId())) {
            log.info(Messages.get(
                    "log.application_core.tokendance.service.impl.token_dance_account_service_impl.2",
                    providerId,
                    adminUserId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.2"));
        }
        return exchange(authorization, request.getCode(), username);
    }

    @Override
    public TokenDanceAccountModels.AuthorizationView authorizationStatus(
            Long providerId, Long adminUserId, String authorizationRef) {
        requireProvider(providerId);
        requireAdmin(adminUserId);
        TokenDanceOAuthAuthorization authorization = findAuthorization(authorizationRef);
        if (authorization == null
                || !Objects.equals(providerId, authorization.getProviderId())
                || !Objects.equals(adminUserId, authorization.getAdminUserId())) {
            log.info(Messages.get(
                    "log.application_core.tokendance.service.impl.token_dance_account_service_impl.3",
                    providerId,
                    adminUserId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.2"));
        }
        expireIfNecessary(authorization);
        return authorizationView(authorization);
    }

    @Override
    public TokenDanceAccountModels.CredentialView credentialStatus(Long providerId) {
        requireProvider(providerId);
        TokenDanceCredential credential = credentialStore.active(providerId);
        TokenDanceAccountModels.CredentialView view = new TokenDanceAccountModels.CredentialView();
        view.setProviderId(providerId);
        view.setBound(credential != null);
        if (credential != null) {
            view.setCredentialVersion(credential.getCredentialVersion());
            view.setCredentialHint(credential.getCredentialHint());
            view.setAuthorizedBy(credential.getCreateBy());
            view.setAuthorizedAt(credential.getAuthorizedAt());
        }
        return view;
    }

    @Override
    public void revokeCredential(Long providerId, String username) {
        requireProvider(providerId);
        credentialStore.revokeActive(providerId, username);
        balanceCache.keySet().removeIf(key -> Objects.equals(key.providerId(), providerId));
    }

    @Override
    public TokenDanceAccountModels.BalanceView queryBalance(Long providerId, boolean force) {
        requireProvider(providerId);
        return queryBalance(credentialStore.requireActive(providerId), force);
    }

    private TokenDanceAccountModels.AuthorizationView exchange(
            TokenDanceOAuthAuthorization authorization, String code, String username) {
        expireIfNecessary(authorization);
        if (AUTH_SUCCEEDED.equals(authorization.getStatus())) {
            return authorizationView(authorization);
        }
        if (AUTH_EXCHANGING.equals(authorization.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.3"));
        }
        if (!AUTH_PENDING.equals(authorization.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.tokendance.service.impl.token_dance_account_service_impl.4",
                    authorization.getAuthorizationRef(),
                    authorization.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.4"));
        }
        String safeCode = StrUtil.trim(code);
        if (StrUtil.isBlank(safeCode) || safeCode.length() > 4096) {
            log.info(Messages.get(
                    "log.application_core.tokendance.service.impl.token_dance_account_service_impl.5",
                    authorization.getAuthorizationRef()));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.5"));
        }
        String verifier = authorization.getVerifierValue();
        Date now = new Date();
        int claimed = authorizationMapper.update(
                null,
                Wrappers.<TokenDanceOAuthAuthorization>lambdaUpdate()
                        .eq(TokenDanceOAuthAuthorization::getId, authorization.getId())
                        .eq(TokenDanceOAuthAuthorization::getStatus, AUTH_PENDING)
                        .set(TokenDanceOAuthAuthorization::getStatus, AUTH_EXCHANGING)
                        .set(TokenDanceOAuthAuthorization::getUpdateBy, username)
                        .set(TokenDanceOAuthAuthorization::getUpdateTime, now));
        if (claimed != 1) {
            TokenDanceOAuthAuthorization latest = authorizationMapper.selectById(authorization.getId());
            if (latest != null && AUTH_SUCCEEDED.equals(latest.getStatus())) {
                return authorizationView(latest);
            }
            log.info(Messages.get(
                    "log.application_core.tokendance.service.impl.token_dance_account_service_impl.6",
                    authorization.getAuthorizationRef()));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.3"));
        }
        authorization.setStatus(AUTH_EXCHANGING);
        final String apiKey;
        try {
            apiKey = portalClient.exchangeApiKey(safeCode, verifier);
        } catch (TokenDancePortalException ex) {
            finishAuthorizationFailure(authorization, ex.getErrorCode(), username);
            throw new ServiceException(ex.getMessage());
        }
        final TokenDanceCredential credential;
        try {
            credential = credentialStore.activate(
                    authorization.getProviderId(), authorization.getAdminUserId(), username, apiKey);
        } catch (RuntimeException ex) {
            log.error(
                    Messages.get(
                            "log.application_core.tokendance.service.impl.token_dance_account_service_impl.7",
                            authorization.getAuthorizationRef()),
                    ex);
            finishAuthorizationFailure(authorization, "CREDENTIAL_STORE_FAILED", username);
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.1"));
        }
        authorization.setStatus(AUTH_SUCCEEDED);
        authorization.setCredentialVersion(credential.getCredentialVersion());
        authorization.setExchangedAt(new Date());
        authorization.setVerifierValue(null);
        authorization.setFailureCode(null);
        authorization.setUpdateBy(username);
        authorization.setUpdateTime(new Date());
        try {
            authorizationMapper.update(
                    authorization,
                    Wrappers.<TokenDanceOAuthAuthorization>lambdaUpdate()
                            .eq(TokenDanceOAuthAuthorization::getId, authorization.getId())
                            .eq(TokenDanceOAuthAuthorization::getStatus, AUTH_EXCHANGING)
                            .set(TokenDanceOAuthAuthorization::getVerifierValue, null));
        } catch (RuntimeException ex) {
            log.error(
                    Messages.get(
                            "log.application_core.tokendance.service.impl.token_dance_account_service_impl.8",
                            authorization.getAuthorizationRef()),
                    ex);
        }
        balanceCache.keySet().removeIf(key -> Objects.equals(key.providerId(), authorization.getProviderId()));
        return authorizationView(authorization);
    }

    private TokenDanceAccountModels.BalanceView queryBalance(ResolvedTokenDanceCredential credential, boolean force) {
        BalanceKey key = new BalanceKey(credential.getProviderId(), credential.getCredentialVersion());
        long now = System.currentTimeMillis();
        BalanceCacheEntry cached = balanceCache.get(key);
        long ttl = Math.max(0L, Math.min(properties.getBalanceCacheMillis(), 60_000L));
        if (!force && cached != null && now - cached.createdAt() < ttl) {
            return cached.value();
        }
        CompletableFuture<TokenDanceAccountModels.BalanceView> leader = new CompletableFuture<>();
        CompletableFuture<TokenDanceAccountModels.BalanceView> running = balanceInflight.putIfAbsent(key, leader);
        if (running != null) {
            return await(running, "余额查询失败");
        }
        try {
            TokenDancePortalModels.Balance raw = portalClient.queryBalance(credential.getApiKey());
            TokenDanceAccountModels.BalanceView view = new TokenDanceAccountModels.BalanceView();
            view.setProviderId(credential.getProviderId());
            view.setCredentialVersion(credential.getCredentialVersion());
            view.setBalance(toCny(raw.getBalanceMicros()));
            view.setTotalCredits(toCny(raw.getCreditsMicros()));
            view.setCreditsUsed(toCny(raw.getCreditsUsedMicros()));
            view.setUnit("CNY");
            view.setSourceUnit("microCNY");
            view.setQueriedAt(new Date());
            balanceCache.put(key, new BalanceCacheEntry(System.currentTimeMillis(), view));
            leader.complete(view);
            return view;
        } catch (RuntimeException ex) {
            leader.completeExceptionally(ex);
            throw ex;
        } finally {
            balanceInflight.remove(key, leader);
        }
    }

    private void finishAuthorizationFailure(
            TokenDanceOAuthAuthorization authorization, String failureCode, String username) {
        authorization.setStatus(AUTH_FAILED);
        authorization.setFailureCode(safeCode(failureCode));
        authorization.setVerifierValue(null);
        authorization.setUpdateBy(username);
        authorization.setUpdateTime(new Date());
        authorizationMapper.update(
                authorization,
                Wrappers.<TokenDanceOAuthAuthorization>lambdaUpdate()
                        .eq(TokenDanceOAuthAuthorization::getId, authorization.getId())
                        .eq(TokenDanceOAuthAuthorization::getStatus, AUTH_EXCHANGING)
                        .set(TokenDanceOAuthAuthorization::getVerifierValue, null));
    }

    private void expireIfNecessary(TokenDanceOAuthAuthorization authorization) {
        if (authorization != null
                && AUTH_PENDING.equals(authorization.getStatus())
                && authorization.getExpiresAt() != null
                && authorization.getExpiresAt().before(new Date())) {
            authorization.setStatus(AUTH_EXPIRED);
            authorization.setVerifierValue(null);
            authorization.setFailureCode("AUTH_EXPIRED");
            authorization.setUpdateTime(new Date());
            authorizationMapper.update(
                    authorization,
                    Wrappers.<TokenDanceOAuthAuthorization>lambdaUpdate()
                            .eq(TokenDanceOAuthAuthorization::getId, authorization.getId())
                            .eq(TokenDanceOAuthAuthorization::getStatus, AUTH_PENDING)
                            .set(TokenDanceOAuthAuthorization::getVerifierValue, null));
        }
    }

    private TokenDanceOAuthAuthorization findAuthorization(String authorizationRef) {
        if (StrUtil.isBlank(authorizationRef) || authorizationRef.length() > 64) {
            return null;
        }
        return authorizationMapper
                .selectList(Wrappers.<TokenDanceOAuthAuthorization>lambdaQuery()
                        .eq(TokenDanceOAuthAuthorization::getAuthorizationRef, authorizationRef.trim())
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private TokenDanceAccountModels.AuthorizationView authorizationView(TokenDanceOAuthAuthorization authorization) {
        TokenDanceAccountModels.AuthorizationView view = new TokenDanceAccountModels.AuthorizationView();
        view.setAuthorizationRef(authorization.getAuthorizationRef());
        view.setProviderId(authorization.getProviderId());
        view.setMode(authorization.getAuthorizationMode());
        view.setStatus(authorization.getStatus());
        view.setCredentialVersion(authorization.getCredentialVersion());
        view.setExpiresAt(authorization.getExpiresAt());
        view.setExchangedAt(authorization.getExchangedAt());
        if (AUTH_EXPIRED.equals(authorization.getStatus())) {
            view.setFailureReason(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.10"));
        } else if (AUTH_FAILED.equals(authorization.getStatus())) {
            view.setFailureReason(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.11"));
        }
        return view;
    }

    private String buildAuthorizationUrl(String callbackUrl, String verifier, String appUrl, String keyName) {
        StringBuilder url = new StringBuilder(portalClient.authorizationEndpoint()).append('?');
        if (StrUtil.isNotBlank(callbackUrl)) {
            url.append("callback_url=").append(encode(callbackUrl)).append('&');
        }
        url.append("code_challenge=")
                .append(encode(codeChallenge(verifier)))
                .append("&code_challenge_method=S256")
                .append("&app_url=")
                .append(encode(appUrl))
                .append("&key_name=")
                .append(encode(keyName));
        return url.toString();
    }

    private String normalizeMode(String raw) {
        String mode = StrUtil.blankToDefault(StrUtil.trim(raw), MODE_CALLBACK).toUpperCase();
        if (!MODE_CALLBACK.equals(mode) && !MODE_HEADLESS.equals(mode)) {
            log.info(Messages.get("log.application_core.tokendance.service.impl.token_dance_account_service_impl.9"));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.6"));
        }
        return mode;
    }

    private String validateCallbackUrl(String value) {
        try {
            URI uri = URI.create(StrUtil.trim(value));
            if ((!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme()))
                    || StrUtil.isBlank(uri.getHost())
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || uri.getRawQuery() != null
                    || value.length() > 1024
                    || !uri.getPath().endsWith("/tokendance/oauth/callback")) {
                throw new IllegalArgumentException("invalid callback url");
            }
            return uri.toString();
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.tokendance.service.impl.token_dance_account_service_impl.10"));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.14"));
        }
    }

    private void requireAdmin(Long adminUserId) {
        if (adminUserId == null) {
            log.info(Messages.get("log.application_core.tokendance.service.impl.token_dance_account_service_impl.11"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.9"));
        }
    }

    private RightHandAiProvider requireProvider(Long providerId) {
        RightHandAiProvider provider =
                providerId == null ? null : providerService.selectRightHandAiProviderById(providerId);
        if (provider == null || !PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(provider.getProviderCode()))) {
            log.info(Messages.get(
                    "log.application_core.tokendance.service.impl.token_dance_account_service_impl.12", providerId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.7"));
        }
        return provider;
    }

    private BigDecimal toCny(BigDecimal micros) {
        if (micros == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.2"));
        }
        return micros.divide(MICRO_CNY);
    }

    private String randomUrlToken(int bytes) {
        byte[] value = new byte[bytes];
        secureRandom.nextBytes(value);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private String codeChallenge(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.tokendance.service.impl.token_dance_account_service_impl.13"),
                    ex);
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.8"));
        }
    }

    private String sha256(String value) {
        try {
            return java.util.HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.tokendance.service.impl.token_dance_account_service_impl.14"),
                    ex);
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.service.impl.token_dance_account_service_impl.9"));
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String safeCode(String code) {
        String value = StrUtil.blankToDefault(StrUtil.trim(code), "UNKNOWN").toUpperCase();
        return value.matches("[A-Z0-9_-]{1,64}") ? value : "UNKNOWN";
    }

    private <T> T await(CompletableFuture<T> future, String message) {
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceException(message);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof ServiceException serviceException) {
                throw serviceException;
            }
            if (cause instanceof TokenDancePortalException portalException) {
                throw new ServiceException(portalException.getMessage());
            }
            throw new ServiceException(message);
        }
    }

    private record BalanceKey(Long providerId, Integer credentialVersion) {}

    private record BalanceCacheEntry(long createdAt, TokenDanceAccountModels.BalanceView value) {}
}
