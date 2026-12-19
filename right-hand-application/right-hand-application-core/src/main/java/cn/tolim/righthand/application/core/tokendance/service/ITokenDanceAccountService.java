package cn.tolim.righthand.application.core.tokendance.service;

import cn.tolim.righthand.application.core.tokendance.model.TokenDanceAccountModels;

public interface ITokenDanceAccountService {
    TokenDanceAccountModels.AuthorizationView startAuthorization(
            Long providerId,
            Long adminUserId,
            String username,
            TokenDanceAccountModels.AuthorizationStartRequest request);

    TokenDanceAccountModels.AuthorizationView completeAuthorization(
            Long providerId,
            Long adminUserId,
            String username,
            TokenDanceAccountModels.AuthorizationCompleteRequest request);

    TokenDanceAccountModels.AuthorizationView authorizationStatus(
            Long providerId, Long adminUserId, String authorizationRef);

    TokenDanceAccountModels.CredentialView credentialStatus(Long providerId);

    void revokeCredential(Long providerId, String username);

    TokenDanceAccountModels.BalanceView queryBalance(Long providerId, boolean force);
}
