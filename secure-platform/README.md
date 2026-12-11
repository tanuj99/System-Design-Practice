# Secure Platform (Assignment 11)

Self-contained Java 17 implementation of authentication, RBAC, resilience, rate limiting, and observability for the social platform.

## Run

```bash
mkdir -p out
javac -d out $(find src/main/java src/test/java -name '*.java')
java -cp out secureplatform.SecurityComponentsTest
java -cp out secureplatform.Main
```

The server listens on port 8080. Set `JWT_SECRET` to a high-entropy secret in real environments.

Endpoints: `POST /signup`, `POST /login`, `POST /refresh`, protected `POST /post`, admin-only `DELETE /post/:id`, and `GET /metrics`.

The token bucket allows five post requests per user per minute. The circuit breaker wraps the in-memory post-store dependency and moves CLOSED → OPEN after three failures, then to HALF_OPEN after its cooldown.
