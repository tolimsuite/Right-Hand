package com.righthand.realtime.service.ticket;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class RealtimeTicketService {
    private static final int TICKET_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock;
    private final long ttlMs;
    private final ConcurrentMap<String, StoredTicket> tickets = new ConcurrentHashMap<>();

    public RealtimeTicketService(Clock clock, @Value("${right-hand.realtime.ticket-ttl-ms:30000}") long ttlMs) {
        if (ttlMs < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.ticket-ttl-ms must be positive: " + ttlMs);
        }
        this.clock = clock;
        this.ttlMs = ttlMs;
    }

    public RealtimeTicket issue(String channel) {
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        Instant now = clock.instant();
        purgeExpired(now);
        Instant expiresAt = now.plusMillis(ttlMs);
        String value = nextTicketValue();
        tickets.put(value, new StoredTicket(channel, expiresAt));
        return new RealtimeTicket(value, channel, expiresAt);
    }

    public Optional<RealtimeTicket> consume(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return Optional.empty();
        }
        StoredTicket stored = tickets.remove(ticket);
        if (stored == null || !stored.expiresAt().isAfter(clock.instant())) {
            return Optional.empty();
        }
        return Optional.of(new RealtimeTicket(ticket, stored.channel(), stored.expiresAt()));
    }

    public int activeTicketCount() {
        purgeExpired(clock.instant());
        return tickets.size();
    }

    @Scheduled(fixedDelayString = "${right-hand.realtime.ticket-cleanup-interval-ms:30000}")
    public void purgeExpired() {
        purgeExpired(clock.instant());
    }

    private void purgeExpired(Instant now) {
        tickets.forEach((value, stored) -> {
            if (!stored.expiresAt().isAfter(now)) {
                tickets.remove(value, stored);
            }
        });
    }

    private String nextTicketValue() {
        byte[] bytes = new byte[TICKET_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private record StoredTicket(String channel, Instant expiresAt) {
    }
}
