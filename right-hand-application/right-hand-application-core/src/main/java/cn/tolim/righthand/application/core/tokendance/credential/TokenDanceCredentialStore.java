package cn.tolim.righthand.application.core.tokendance.credential;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.tokendance.domain.TokenDanceCredential;
import cn.tolim.righthand.application.core.tokendance.mapper.TokenDanceCredentialMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenDanceCredentialStore {
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_RETIRED = "RETIRED";
    private static final String STATUS_REVOKED = "REVOKED";

    private final TokenDanceCredentialMapper credentialMapper;

    @Transactional(rollbackFor = Exception.class)
    public TokenDanceCredential activate(Long providerId, Long adminUserId, String username, String apiKey) {
        if (providerId == null || adminUserId == null || StrUtil.isBlank(apiKey)) {
            log.error(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.1",
                    providerId,
                    adminUserId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.1"));
        }
        if (credentialMapper.lockProvider(providerId) == null) {
            log.error(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.2", providerId));
            throw new ServiceException(
                    Messages.get("error.application_core.providerbalance.service.provider_balance_service.1"));
        }
        Integer maxVersion = credentialMapper.selectMaxVersion(providerId);
        int version = (maxVersion == null ? 0 : maxVersion) + 1;
        if (version <= 0) {
            log.error(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.3", providerId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.2"));
        }
        Date now = new Date();
        credentialMapper.update(
                null,
                Wrappers.<TokenDanceCredential>lambdaUpdate()
                        .eq(TokenDanceCredential::getProviderId, providerId)
                        .eq(TokenDanceCredential::getStatus, STATUS_ACTIVE)
                        .set(TokenDanceCredential::getStatus, STATUS_RETIRED)
                        .set(TokenDanceCredential::getRetiredAt, now)
                        .set(TokenDanceCredential::getUpdateBy, username)
                        .set(TokenDanceCredential::getUpdateTime, now));

        String normalized = apiKey.trim();
        TokenDanceCredential credential = new TokenDanceCredential();
        credential.setProviderId(providerId);
        credential.setCredentialVersion(version);
        credential.setAdminUserId(adminUserId);
        credential.setCredentialValue(normalized);
        credential.setCredentialFingerprint(sha256(normalized));
        credential.setCredentialHint(maskedHint(normalized));
        credential.setSourceType("OAUTH");
        credential.setStatus(STATUS_ACTIVE);
        credential.setAuthorizedAt(now);
        credential.setCreateBy(username);
        credential.setCreateTime(now);
        credential.setUpdateBy(username);
        credential.setUpdateTime(now);
        credentialMapper.insert(credential);
        if (credentialMapper.syncProviderApiKey(providerId, normalized, username, now) != 1) {
            log.error(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.4", providerId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.1"));
        }
        return credential;
    }

    public TokenDanceCredential active(Long providerId) {
        if (providerId == null) {
            return null;
        }
        return credentialMapper
                .selectList(Wrappers.<TokenDanceCredential>lambdaQuery()
                        .select(
                                TokenDanceCredential::getId,
                                TokenDanceCredential::getProviderId,
                                TokenDanceCredential::getCredentialVersion,
                                TokenDanceCredential::getAdminUserId,
                                TokenDanceCredential::getCredentialValue,
                                TokenDanceCredential::getCredentialHint,
                                TokenDanceCredential::getSourceType,
                                TokenDanceCredential::getStatus,
                                TokenDanceCredential::getAuthorizedAt,
                                TokenDanceCredential::getCreateBy,
                                TokenDanceCredential::getCreateTime)
                        .eq(TokenDanceCredential::getProviderId, providerId)
                        .eq(TokenDanceCredential::getStatus, STATUS_ACTIVE)
                        .orderByDesc(TokenDanceCredential::getCredentialVersion)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    public ResolvedTokenDanceCredential requireActive(Long providerId) {
        TokenDanceCredential credential = active(providerId);
        if (credential == null) {
            log.info(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.5", providerId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.3"));
        }
        return resolve(credential);
    }

    public ResolvedTokenDanceCredential requireVersion(Long providerId, Integer credentialVersion) {
        TokenDanceCredential credential = credentialVersion == null
                ? null
                : credentialMapper
                        .selectList(Wrappers.<TokenDanceCredential>lambdaQuery()
                                .select(
                                        TokenDanceCredential::getId,
                                        TokenDanceCredential::getProviderId,
                                        TokenDanceCredential::getCredentialVersion,
                                        TokenDanceCredential::getCredentialValue,
                                        TokenDanceCredential::getStatus)
                                .eq(TokenDanceCredential::getProviderId, providerId)
                                .eq(TokenDanceCredential::getCredentialVersion, credentialVersion)
                                .last("limit 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
        if (credential == null) {
            log.error(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.6",
                    providerId,
                    credentialVersion));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.2"));
        }
        if (!STATUS_ACTIVE.equals(credential.getStatus()) && !STATUS_RETIRED.equals(credential.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.7",
                    providerId,
                    credentialVersion));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.4"));
        }
        return resolve(credential);
    }

    @Transactional(rollbackFor = Exception.class)
    public void revokeActive(Long providerId, String username) {
        if (credentialMapper.lockProvider(providerId) == null) {
            log.error(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.8", providerId));
            throw new ServiceException(
                    Messages.get("error.application_core.providerbalance.service.provider_balance_service.1"));
        }
        Date now = new Date();
        credentialMapper.update(
                null,
                Wrappers.<TokenDanceCredential>lambdaUpdate()
                        .eq(TokenDanceCredential::getProviderId, providerId)
                        .eq(TokenDanceCredential::getStatus, STATUS_ACTIVE)
                        .set(TokenDanceCredential::getStatus, STATUS_REVOKED)
                        .set(TokenDanceCredential::getRevokedAt, now)
                        .set(TokenDanceCredential::getUpdateBy, username)
                        .set(TokenDanceCredential::getUpdateTime, now));
        if (credentialMapper.clearProviderApiKey(providerId, username, now) != 1) {
            log.error(Messages.get(
                    "log.application_core.tokendance.credential.token_dance_credential_store.9", providerId));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.5"));
        }
    }

    private ResolvedTokenDanceCredential resolve(TokenDanceCredential credential) {
        String apiKey = credential.getCredentialValue();
        return new ResolvedTokenDanceCredential(credential.getProviderId(), credential.getCredentialVersion(), apiKey);
    }

    private String maskedHint(String apiKey) {
        int suffixLength = Math.min(4, apiKey.length());
        return "****" + apiKey.substring(apiKey.length() - suffixLength);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.tokendance.credential.token_dance_credential_store.10"), ex);
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.1"));
        }
    }
}
