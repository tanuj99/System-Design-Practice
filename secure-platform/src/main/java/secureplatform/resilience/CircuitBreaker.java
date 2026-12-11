package secureplatform.resilience;

import java.time.Duration;
import java.util.function.Supplier;

public final class CircuitBreaker {
    public enum State { CLOSED, OPEN, HALF_OPEN }
    private final int failureThreshold; private final long openNanos; private int failures; private long openedAt; private State state = State.CLOSED;
    public CircuitBreaker(int failureThreshold, Duration openFor) { this.failureThreshold = failureThreshold; this.openNanos = openFor.toNanos(); }
    public synchronized State state() { if (state == State.OPEN && System.nanoTime() - openedAt >= openNanos) state = State.HALF_OPEN; return state; }
    public <T> T execute(Supplier<T> action) { synchronized (this) { if (state() == State.OPEN) throw new IllegalStateException("Circuit is open"); }
        try { T result = action.get(); synchronized (this) { failures = 0; state = State.CLOSED; } return result; }
        catch (RuntimeException e) { synchronized (this) { if (++failures >= failureThreshold) { state = State.OPEN; openedAt = System.nanoTime(); } } throw e; }
    }
}
