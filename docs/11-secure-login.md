# Secure Login System

## Section A — Theory

### JWT deep dive

A JSON Web Token has three Base64URL-encoded segments separated by dots:

```text
base64url(header).base64url(payload).base64url(signature)
```

The header identifies the token type and signing algorithm, for example `{ "alg": "HS256", "typ": "JWT" }`. The payload contains claims such as `sub` (user ID), `role`, `iat`, `exp`, `jti`, and a token type. The payload is not encrypted; anyone holding the token can decode it, so secrets and personal data do not belong there. The signature is computed over the exact ASCII bytes of `header.payload`. With HS256, the server calculates `HMAC-SHA256(serverSecret, signingInput)` and compares it to the supplied signature using a constant-time comparison. It must also validate the expected algorithm, token type, issuer/audience where used, and expiry. A valid signature alone does not mean the token is appropriate for every endpoint.

The login response contains a short-lived access token and a longer-lived refresh token. The client sends only the access token to APIs. When it expires, it sends the refresh token to `/refresh`; the server verifies its signature and `type=refresh`, checks that the session/user is still active, and issues a new access token. A production implementation stores refresh-token identifiers hashed in a session table, rotates the refresh token on every use, and revokes the old token. This limits replay after token theft.

A common vulnerability is accepting `alg=none` or allowing the token header to choose an asymmetric algorithm while verifying with the wrong key type. The mitigation is an algorithm allow-list configured on the server (HS256 here), rejecting every other algorithm, verifying the expected token type and claims, and keeping the signing secret out of source control. Never trust role claims without signature verification.

### RBAC versus ABAC

Role-based access control maps a principal to named roles and roles to permissions. It is easy to audit and fast to evaluate, but coarse-grained when access depends on resource ownership or context. Attribute-based access control evaluates attributes of the user, resource, action, and environment, such as “a moderator can delete posts reported in their region during an active shift.” ABAC is more expressive but harder to explain, test, and govern.

The platform RBAC model is:

| Role | Permissions |
|---|---|
| `user` | Sign up, log in, create posts within quota, and read feeds |
| `moderator` | User permissions plus review reports, hide content, and moderate posts |
| `admin` | All platform operations, including deleting any post, managing roles, and revoking sessions |

The implementation separates authentication (`AuthMiddleware`) from authorization (`RbacMiddleware`). A later ABAC rule can refine this with ownership checks: `user` may delete only when `post.authorId == claims.sub`, while `admin` may delete any post.

### Token bucket versus leaky bucket

Token bucket stores tokens up to a capacity and refills at a fixed rate. Each request consumes one token. It enforces a long-term average while allowing a controlled burst up to the capacity, which is useful for user-facing APIs where a brief burst is acceptable. The implementation uses this model for five posts per minute per user.

Leaky bucket drains requests at a fixed rate, commonly by queueing them. It produces smooth output and is useful for protecting a downstream service that cannot tolerate bursts. The trade-off is queue memory and added latency; a full queue must reject requests. I would choose token bucket for fairness and responsiveness at the API edge, and leaky bucket for a strict egress/shaping boundary.

## Section B — Implementation

`secure-platform/src/main/java` contains the runnable service. It uses PBKDF2-HMAC-SHA256 with a random salt for passwords, custom HS256 JWT middleware, signup/login/refresh handlers, RBAC, and an in-memory post repository. `SecurityComponentsTest` proves password verification, JWT verification, the fifth-versus-sixth token-bucket decision, and circuit-breaker tripping.

Every request receives an `X-Request-Id` and `X-Trace-Id`. A structured JSON log records method, path, status, IDs, and duration. `GET /metrics` exposes request counters and duration totals in Prometheus-compatible text. `TraceEventBus` carries the originating trace ID into asynchronous `PostCreated` handling.

## Section C — Interview design

Passwords are never stored directly. Signup generates a cryptographically random salt and stores the PBKDF2 parameters, salt, and derived key. Login performs the same derivation and constant-time comparison. Production settings should be calibrated to the deployment’s hardware and upgraded to Argon2id where available. Password reset tokens are random, single-use, short-lived, and stored only as hashes.

Access tokens are short-lived (15 minutes in this exercise); refresh tokens last longer (seven days), have a distinct type claim, and are accepted only by `/refresh`. Refresh tokens are rotated and stored hashed with a session ID, user ID, expiry, device metadata, and `revokedAt`. Logout revokes the session. Password change, suspicious activity, and administrator action revoke all sessions. Access-token revocation is handled by short expiry plus a user/session version check when immediate invalidation is required.

Brute-force protection combines per-account and per-IP login limits, exponential backoff after failures, generic login errors, and alerting on distributed failures. Post creation uses a per-user token bucket. Limits are applied before expensive work and return `429` with a retry hint. In a multi-instance deployment, buckets move to Redis or another atomic shared store; the local implementation is intentionally deterministic and dependency-free.

Security events are observable separately from ordinary application logs: login success/failure, refresh reuse, session revocation, authorization failures, rate-limit blocks, and circuit-breaker transitions include request ID, trace ID, actor, source IP (with privacy controls), and outcome. Metrics include request totals, latency, 401/403/429 counts, login failures, refresh failures, and breaker state. Logs are JSON, redacted, access-controlled, retained according to policy, and shipped to a central store. Alerts fire on abnormal failure rates or privilege changes.

The circuit breaker around the post-store dependency prevents repeated downstream calls after three consecutive failures. It opens immediately, rejects fast while open, permits one probe in half-open after cooldown, and closes after a successful probe. Retries, timeouts, idempotency keys, and a dead-letter path would complement it in a production database/eventing implementation.
