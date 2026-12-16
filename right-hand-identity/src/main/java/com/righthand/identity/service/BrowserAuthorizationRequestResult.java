package com.righthand.identity.service;

import java.time.Instant;

public record BrowserAuthorizationRequestResult(String authorizationUrl, Instant expiresAt) {
}
