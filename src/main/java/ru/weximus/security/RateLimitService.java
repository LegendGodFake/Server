package ru.weximus.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public enum RateLimitTier {
        AUTH(10, Duration.ofMinutes(1)),
        CONFIG_LOAD(30, Duration.ofMinutes(1)),
        CONFIG_SAVE(20, Duration.ofMinutes(1)),
        LIST_OPERATIONS(50, Duration.ofMinutes(1)),
        KEY_OPERATIONS(30, Duration.ofMinutes(1));

        private final int limit;
        private final Duration window;

        RateLimitTier(int limit, Duration window) {
            this.limit = limit;
            this.window = window;
        }

        public int getLimit() { return limit; }
        public Duration getWindow() { return window; }
    }

    public boolean tryConsume(String key, RateLimitTier tier) {
        Bucket bucket = buckets.computeIfAbsent(key, k -> {
            Bandwidth limit = Bandwidth.classic(tier.getLimit(), Refill.intervally(tier.getLimit(), tier.getWindow()));
            return Bucket.builder().addLimit(limit).build();
        });

        return bucket.tryConsume(1);
    }

    public void cleanupOldBuckets() {
        buckets.entrySet().removeIf(entry -> {
            Bucket bucket = entry.getValue();
            return !bucket.tryConsume(0);
        });
    }
}