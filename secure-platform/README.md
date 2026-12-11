# Secure Platform (Assignments 11–12)

Self-contained Java 8 implementation of authentication, RBAC, resilience, rate limiting, observability, and scalable feed fan-out for the social platform.

## Run

```bash
mkdir -p out
javac -d out $(find src/main/java src/test/java -name '*.java')
java -cp out secureplatform.SecurityComponentsTest
java -cp out secureplatform.FeedServiceTest
java -cp out secureplatform.FeedBenchmark
java -cp out secureplatform.Main
```

The server listens on port 8080. Set `JWT_SECRET` to a high-entropy secret in real environments.

Endpoints: `POST /signup`, `POST /login`, `POST /refresh`, protected `POST /post`, `POST /follow`, `GET /feed`, `POST /like`, admin-only `DELETE /post/:id`, and `GET /metrics`.

The token bucket allows five post requests per user per minute. The circuit breaker wraps the in-memory post-store dependency and moves CLOSED → OPEN after three failures, then to HALF_OPEN after its cooldown.

## Feed modes

`FEED_MODE=PULL`, `FEED_MODE=PUSH`, or `FEED_MODE=HYBRID` selects the implementation. Hybrid is the default. `FEED_CELEBRITY_THRESHOLD=10000` controls when an author stops being fanned out on write. `FEED_RECENCY_WEIGHT` and `FEED_LIKE_WEIGHT` control the ranking score. Push updates are processed asynchronously from the trace-carrying `PostCreated` event, so a newly created post may be briefly eventual-consistent in followers’ feeds.

Example end-to-end flow:

```bash
curl -X POST localhost:8080/signup -H 'Content-Type: application/json' \
  -d '{"email":"a@example.com","password":"correct horse battery staple"}'
# Login, export accessToken from the response, then:
curl -X POST localhost:8080/post -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"content":"hello"}'
curl localhost:8080/feed -H "Authorization: Bearer $TOKEN"
```

The complete capstone architecture, lifecycle, trade-offs, failure modes, and scaling plan are in `../docs/12-feed-hld.md`.
