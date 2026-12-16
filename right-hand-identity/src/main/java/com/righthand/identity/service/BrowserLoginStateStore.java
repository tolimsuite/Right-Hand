package com.righthand.identity.service;

import com.righthand.identity.infrastructure.persistence.BrowserLoginStateRepository;
import com.righthand.identity.infrastructure.persistence.ConsumedBrowserLoginState;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BrowserLoginStateStore {
    private final BrowserLoginStateRepository repository;

    public BrowserLoginStateStore(BrowserLoginStateRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void create(
            String state, String codeVerifier, String redirectUri, Instant expiresAt, Instant createdAt) {
        repository.create(state, codeVerifier, redirectUri, expiresAt, createdAt);
    }

    @Transactional
    public Optional<ConsumedBrowserLoginState> consume(String state, Instant now) {
        return repository.consume(state, now);
    }

    public int deleteExpired(Instant now) {
        return repository.deleteExpired(now);
    }
}
