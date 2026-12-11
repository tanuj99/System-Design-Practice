package secureplatform.ratelimit;

import java.util.concurrent.ConcurrentHashMap;

public final class PerUserRateLimiter {
    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>(); private final int capacity; private final double refill;
    public PerUserRateLimiter(int capacity, double refillPerSecond) { this.capacity = capacity; this.refill = refillPerSecond; }
    public boolean allow(String userId) { long now = System.nanoTime(); return buckets.computeIfAbsent(userId, k -> new TokenBucket(capacity, refill, now)).tryConsume(now); }
}
