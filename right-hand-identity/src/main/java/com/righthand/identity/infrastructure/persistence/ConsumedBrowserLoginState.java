package com.righthand.identity.infrastructure.persistence;

public record ConsumedBrowserLoginState(String codeVerifier, String redirectUri) {
}
