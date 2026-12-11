package secureplatform.ratelimit;

public final class TokenBucket {
    private final double capacity, refillPerNanos; private double tokens; private long lastNanos;
    public TokenBucket(int capacity, double refillPerSecond, long nowNanos) { this.capacity = capacity; this.refillPerNanos = refillPerSecond / 1_000_000_000d; this.tokens = capacity; this.lastNanos = nowNanos; }
    public synchronized boolean tryConsume(long nowNanos) { refill(nowNanos); if (tokens < 1) return false; tokens--; return true; }
    private void refill(long now) { if (now > lastNanos) { tokens = Math.min(capacity, tokens + (now - lastNanos) * refillPerNanos); lastNanos = now; } }
}
