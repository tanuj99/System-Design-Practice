package secureplatform;

import java.time.Duration;
import secureplatform.auth.*;
import secureplatform.ratelimit.TokenBucket;
import secureplatform.resilience.CircuitBreaker;

public final class SecurityComponentsTest {
    public static void main(String[] args) throws Exception {
        PasswordHasher hasher = new PasswordHasher(); String encoded = hasher.hash("correct horse battery staple");
        check(hasher.matches("correct horse battery staple", encoded), "password should verify"); check(!hasher.matches("wrong", encoded), "wrong password should fail");
        JwtService jwt = new JwtService("01234567890123456789012345678901", 60, 3600); String token = jwt.issue("u1", "user", false); check(jwt.verify(token, false).subject().equals("u1"), "JWT subject");
        TokenBucket bucket = new TokenBucket(5, 0, 0); for (int i=0;i<5;i++) check(bucket.tryConsume(0), "first five requests allowed"); check(!bucket.tryConsume(0), "sixth request blocked");
        CircuitBreaker breaker = new CircuitBreaker(3, Duration.ofSeconds(10)); for (int i=0;i<3;i++) { try { breaker.execute(() -> { throw new RuntimeException("dependency down"); }); } catch (RuntimeException ignored) {} } check(breaker.state() == CircuitBreaker.State.OPEN, "breaker opens after three failures");
        System.out.println("SecurityComponentsTest: PASS");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
