package com.righthand.realtime.service.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RealtimeTicketServiceTest {
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final long TTL_MS = 30_000;

    @Test
    void issueReturnsOpaqueUrlSafeTicketBoundToChannelWithExpiry() {
        MutableClock clock = new MutableClock(START);
        RealtimeTicketService service = new RealtimeTicketService(clock, TTL_MS);

        RealtimeTicket first = service.issue("workspace:7");
        RealtimeTicket second = service.issue("image-generation:9");

        assertThat(first.channel()).isEqualTo("workspace:7");
        assertThat(second.channel()).isEqualTo("image-generation:9");
        assertThat(first.expiresAt()).isEqualTo(START.plusMillis(TTL_MS));
        assertThat(first.ticket()).matches("[A-Za-z0-9_-]{43}");
        assertThat(second.ticket()).matches("[A-Za-z0-9_-]{43}");
        assertThat(first.ticket()).isNotEqualTo(second.ticket());
        assertThat(service.activeTicketCount()).isEqualTo(2);
    }

    @Test
    void consumeReturnsChannelBoundTicketOnlyOnce() {
        MutableClock clock = new MutableClock(START);
        RealtimeTicketService service = new RealtimeTicketService(clock, TTL_MS);
        RealtimeTicket issued = service.issue("workspace:7");

        assertThat(service.consume(issued.ticket())).contains(issued);
        assertThat(service.consume(issued.ticket())).isEmpty();
        assertThat(service.activeTicketCount()).isZero();
    }

    @Test
    void consumeRejectsBlankUnknownAndExpiredTickets() {
        MutableClock clock = new MutableClock(START);
        RealtimeTicketService service = new RealtimeTicketService(clock, TTL_MS);

        assertThat(service.consume(null)).isEmpty();
        assertThat(service.consume(" ")).isEmpty();
        assertThat(service.consume("unknown-ticket")).isEmpty();

        RealtimeTicket beforeExpiry = service.issue("workspace:1");
        clock.advance(Duration.ofMillis(TTL_MS - 1));
        assertThat(service.consume(beforeExpiry.ticket())).contains(beforeExpiry);

        RealtimeTicket atExpiry = service.issue("workspace:1");
        clock.advance(Duration.ofMillis(TTL_MS));
        assertThat(service.consume(atExpiry.ticket())).isEmpty();
        assertThat(service.activeTicketCount()).isZero();
    }

    @Test
    void cleanupRemovesExpiredTicketsWithoutConsumingLiveOnes() {
        MutableClock clock = new MutableClock(START);
        RealtimeTicketService service = new RealtimeTicketService(clock, TTL_MS);
        RealtimeTicket first = service.issue("workspace:1");
        clock.advance(Duration.ofSeconds(10));
        RealtimeTicket second = service.issue("workspace:2");
        clock.advance(Duration.ofSeconds(20));

        service.purgeExpired();

        assertThat(service.activeTicketCount()).isEqualTo(1);
        assertThat(service.consume(first.ticket())).isEmpty();
        assertThat(service.consume(second.ticket())).contains(second);
        assertThat(service.activeTicketCount()).isZero();
    }

    @Test
    void activeTicketCountExcludesTicketsThatHaveExpired() {
        MutableClock clock = new MutableClock(START);
        RealtimeTicketService service = new RealtimeTicketService(clock, TTL_MS);
        service.issue("workspace:1");

        clock.advance(Duration.ofMillis(TTL_MS));

        assertThat(service.activeTicketCount()).isZero();
    }

    @Test
    void concurrentConsumeAllowsExactlyOneWinner() throws Exception {
        RealtimeTicketService service = new RealtimeTicketService(new MutableClock(START), TTL_MS);
        RealtimeTicket issued = service.issue("image-generation:3");
        int contenders = 16;
        ExecutorService consumers = Executors.newFixedThreadPool(contenders);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger consumed = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < contenders; i++) {
                futures.add(consumers.submit(() -> {
                    start.await();
                    if (service.consume(issued.ticket()).isPresent()) {
                        consumed.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            consumers.shutdownNow();
        }
        assertThat(consumed).hasValue(1);
        assertThat(service.activeTicketCount()).isZero();
    }

    @Test
    void concurrentIssueAndConsumeDeliverEveryTicketOnce() throws Exception {
        RealtimeTicketService service = new RealtimeTicketService(new MutableClock(START), TTL_MS);
        int workers = 8;
        int ticketsPerWorker = 100;
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        CountDownLatch start = new CountDownLatch(1);
        Queue<RealtimeTicket> issued = new ConcurrentLinkedQueue<>();
        AtomicInteger consumed = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    for (int j = 0; j < ticketsPerWorker; j++) {
                        issued.add(service.issue("workspace:5"));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
            assertThat(issued).hasSize(workers * ticketsPerWorker);
            assertThat(Set.copyOf(issued.stream().map(RealtimeTicket::ticket).toList()))
                    .hasSize(workers * ticketsPerWorker);
            assertThat(service.activeTicketCount()).isEqualTo(workers * ticketsPerWorker);

            CountDownLatch consumeStart = new CountDownLatch(1);
            List<Future<?>> consumers = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                consumers.add(executor.submit(() -> {
                    consumeStart.await();
                    RealtimeTicket next;
                    while ((next = issued.poll()) != null) {
                        if (service.consume(next.ticket()).isPresent()) {
                            consumed.incrementAndGet();
                        }
                    }
                    return null;
                }));
            }
            consumeStart.countDown();
            for (Future<?> future : consumers) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
        assertThat(consumed).hasValue(workers * ticketsPerWorker);
        assertThat(service.activeTicketCount()).isZero();
    }

    @Test
    void rejectsInvalidConfigurationAndBlankChannel() {
        MutableClock clock = new MutableClock(START);
        RealtimeTicketService service = new RealtimeTicketService(clock, TTL_MS);

        assertThatThrownBy(() -> new RealtimeTicketService(clock, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("right-hand.realtime.ticket-ttl-ms");
        assertThatThrownBy(() -> service.issue(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("channel");
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        private void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
