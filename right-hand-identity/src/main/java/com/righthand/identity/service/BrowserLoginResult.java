package com.righthand.identity.service;

import java.time.Instant;

public record BrowserLoginResult(String accessToken, String tokenType, Instant expiresAt) {
}
