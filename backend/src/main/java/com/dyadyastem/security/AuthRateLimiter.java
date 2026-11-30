package com.dyadyastem.security;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

public final class AuthRateLimiter {

    private static final long NANOS_PER_SECOND = Duration.ofSeconds(1).toNanos();

    private final int maxRequests;
    private final long windowNanos;
    private final int maxClients;
    private final LongSupplier nanoTime;
    private final Map<String, Window> clients = new LinkedHashMap<>();

    public AuthRateLimiter(int maxRequests, Duration window, int maxClients) {
        this(maxRequests, window, maxClients, System::nanoTime);
    }

    AuthRateLimiter(int maxRequests, Duration window, int maxClients, LongSupplier nanoTime) {
        if (maxRequests < 1 || maxClients < 1 || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("Auth rate limit requires positive limits and duration");
        }
        this.maxRequests = maxRequests;
        this.windowNanos = window.toNanos();
        this.maxClients = maxClients;
        this.nanoTime = nanoTime;
    }

    synchronized long retryAfterSeconds(String client) {
        long now = nanoTime.getAsLong();
        Iterator<Window> oldest = clients.values().iterator();
        while (oldest.hasNext()) {
            Window window = oldest.next();
            if (window.remaining(now, windowNanos) > 0) {
                break;
            }
            oldest.remove();
        }

        Window window = clients.get(client);
        if (window == null) {
            if (clients.size() == maxClients) {
                return secondsRoundedUp(clients.values().iterator().next().remaining(now, windowNanos));
            }
            clients.put(client, new Window(now));
            return 0;
        }

        if (window.requests == maxRequests) {
            return secondsRoundedUp(window.remaining(now, windowNanos));
        }
        window.requests++;
        return 0;
    }

    private static long secondsRoundedUp(long nanos) {
        return 1 + (nanos - 1) / NANOS_PER_SECOND;
    }

    private static final class Window {
        private final long startedAt;
        private int requests = 1;

        private Window(long startedAt) {
            this.startedAt = startedAt;
        }

        private long remaining(long now, long windowNanos) {
            return windowNanos - (now - startedAt);
        }
    }
}
