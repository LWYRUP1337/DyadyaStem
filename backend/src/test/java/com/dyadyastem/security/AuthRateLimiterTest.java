package com.dyadyastem.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class AuthRateLimiterTest {

    @Test
    void resetsTheWindowAndRoundsRetryAfterUpToSeconds() {
        AtomicLong time = new AtomicLong();
        var limiter = new AuthRateLimiter(2, Duration.ofSeconds(3), 10, time::get);

        assertThat(limiter.retryAfterSeconds("client")).isZero();
        assertThat(limiter.retryAfterSeconds("client")).isZero();
        time.set(Duration.ofMillis(1200).toNanos());
        assertThat(limiter.retryAfterSeconds("client")).isEqualTo(2);
        time.set(Duration.ofSeconds(3).toNanos());
        assertThat(limiter.retryAfterSeconds("client")).isZero();
    }

    @Test
    void boundsClientStorageWithoutEvictingActiveLimits() {
        AtomicLong time = new AtomicLong();
        var limiter = new AuthRateLimiter(1, Duration.ofSeconds(5), 1, time::get);

        assertThat(limiter.retryAfterSeconds("first")).isZero();
        assertThat(limiter.retryAfterSeconds("second")).isEqualTo(5);
        assertThat(limiter.retryAfterSeconds("first")).isEqualTo(5);
        time.set(Duration.ofSeconds(5).toNanos());
        assertThat(limiter.retryAfterSeconds("second")).isZero();
    }

    @Test
    void acceptsOnlyTheConfiguredNumberOfConcurrentRequests() throws Exception {
        var limiter = new AuthRateLimiter(4, Duration.ofSeconds(60), 10, () -> 0L);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(8);
        try {
            var responses = IntStream.range(0, 16).mapToObj(i -> executor.submit(() -> {
                start.await();
                return limiter.retryAfterSeconds("same-client");
            })).toList();
            start.countDown();
            int accepted = 0;
            for (var response : responses) {
                if (response.get(5, TimeUnit.SECONDS) == 0) {
                    accepted++;
                }
            }
            assertThat(accepted).isEqualTo(4);
        } finally {
            executor.shutdownNow();
        }
    }
}
