# Designing the Twitter/Instagram Feed

## 1. Scope and definition

A feed is a personalized, ordered projection of content that a reader is eligible to see. For this assignment, the feed is the top 20 posts authored by accounts the reader follows, ordered by a configurable ranking score. The implementation supports a time-ordered signal plus engagement, but the architecture deliberately separates eligibility, retrieval, ranking, and pagination so the ranking system can evolve.

The system must support normal users and celebrity authors, where one author can have tens of millions of followers. It should make `POST /post` fast, keep `GET /feed` predictable, tolerate delayed workers and cache failures, and preserve the authentication, rate-limit, request-ID, and trace-ID guarantees introduced in Assignment 11.

## 2. High-level architecture

```text
 Client
   |
   v
+------------------+
| API Gateway      |-- request ID / trace ID / TLS
+------------------+
   |                         |
   v                         v
+------------------+   +----------------+
| Auth + RBAC       |   | Rate limiter   |
| JWT middleware    |   | per user/IP    |
+------------------+   +----------------+
   |
   v
+---------------------------------------------------+
| Feed/Post API servers (stateless)                  |
| POST /post | GET /feed | follow | like | metrics  |
+---------------------------------------------------+
       | synchronous write/read       | async event
       v                              v
  +----------+                 +-------------+
  | DB router|                 | Queue       |
  +----------+                 | PostCreated |
       |                       +-------------+
       v                              |
  +-----------------------+           v
  | DB shards + replicas  |    +----------------+
  | posts / graph / likes |    | Fan-out workers|
  +-----------------------+    +----------------+
       |          ^                    |
       |          |                    v
       |      replica reads      +-------------+
       +------------------------>| Feed cache  |
                                | per user     |
                                +-------------+
                                      |
                                      v
                                GET /feed read
```

The gateway and stateless app servers enforce the Assignment 11 controls. The DB router hashes user or author IDs to the Assignment 9 shard ring. Primary shards accept writes and replicas serve appropriately lag-tolerant feed reads. The queue is the Assignment 10 boundary: a successful post commit emits a `PostCreated` event containing post ID, author ID, and trace ID. Workers consume it idempotently and update cache entries. The cache is a derived, disposable view; the database remains the source of truth.

## 3. Data model and invariants

The core records are:

```text
User(id, role, ...)
Follow(follower_id, author_id, created_at)
Post(id, author_id, body, created_at, like_count)
FeedEntry(reader_id, post_id, author_id, inserted_at, rank_version)
Session(user_id, refresh_token_hash, expires_at, revoked_at)
```

`Follow` is stored by follower and by author so the read path can enumerate followees while fan-out can enumerate followers. `Post` is partitioned by author ID or post ID depending on the database workload; a graph index supports both directions. `FeedEntry` is a cache record and can be rebuilt. Every `PostCreated` event has an idempotency key, normally the event ID or post ID, so retries do not duplicate feed entries. A delete or moderation event removes or masks the post at read time even if an old cache entry remains.

The implementation in `secure-platform/src/main/java/secureplatform/feed` is intentionally in-memory, but the interfaces map directly to these stores. `SocialGraph` models the graph, `FeedService` models the precomputed cache and database merge, and `FeedConfig` contains the deployment policy.

## 4. `POST /post` lifecycle

1. The gateway assigns or forwards `X-Request-Id` and `X-Trace-Id`.
2. JWT middleware verifies the access token, expiry, signature, and role. The per-user token bucket checks the five-posts-per-minute quota before expensive work.
3. The app validates content and writes the post to the author’s DB primary through the shard router. The write is committed before it is visible as durable content.
4. The app publishes `PostCreated(post_id, author_id, trace_id)` to the bounded queue, preferably using an outbox transaction so a DB commit cannot succeed while the event is lost.
5. The API returns `201` without waiting for every follower cache update. This gives stable write latency and makes fan-out work horizontally scalable.
6. A fan-out worker consumes the event, checks an idempotency record, and selects a strategy. For push users it enumerates followers in pages and inserts the post ID into their feed cache. For celebrity authors it records the post in the author timeline only; it does not perform millions of writes.
7. Worker logs retain the original trace ID, event ID, attempt number, queue latency, and number of cache writes. Failures retry with backoff and eventually enter the Assignment 10 dead-letter queue.

The current Java implementation uses `TraceEventBus` as a small queue substitute and invokes `FeedService.onPostCreated` asynchronously. A production queue would add persistence, consumer groups, visibility timeouts, retry topics, and a DLQ.

## 5. `GET /feed` lifecycle

1. The gateway and auth middleware establish the request and trace context. Rate limits for reads can be added separately from the post quota.
2. The feed service evaluates the reader’s follow graph and strategy configuration.
3. In push mode, it reads the reader’s precomputed feed IDs from cache, fetches post bodies in batches, filters deleted/ineligible content, and ranks the result.
4. In pull mode, it queries recent posts from each followee, preferably from read replicas, then performs a k-way merge by timestamp or ranking score. The implementation uses a simple scan and sort to keep the algorithm visible; production code should use per-author cursors and a bounded heap.
5. Hybrid mode reads the cached entries for ordinary authors and pulls recent posts only from celebrity authors. It merges both sets, removes duplicate post IDs, applies eligibility and ranking, and returns the top 20.
6. The response includes a cursor based on the last stable ordering key. It should not use page numbers because new posts would shift every page. Cache misses use request coalescing, bounded TTLs, and stale-while-revalidate to prevent a thundering herd.

The implementation’s score is:

```text
score(post) = recency_weight * 1/(1 + age_minutes)
             + like_count_weight * like_count
```

Weights are environment-configurable. The service sorts by score and uses creation time as a deterministic tie-breaker. The top-20 cap bounds response work.

## 6. Push, pull, and hybrid boundary

Pure pull has low write amplification and fresh reads, but read latency grows with followee count. A user following 10 accounts may be inexpensive; a user following 1,000 accounts requires many shard/replica reads and a large merge. Pull is attractive for low-write systems, long-tail users, and celebrity authors whose follower lists are enormous.

Pure push makes normal reads extremely fast because the work was done at write time. It consumes storage proportional to follower count and turns one celebrity post into 50 million cache writes. It can also create queue lag and hot partitions during viral events.

The hybrid default uses a configurable 10,000-follower boundary. Authors at or below the threshold are pushed to follower caches. Authors above it are pulled when a reader requests a feed. The threshold is not a universal constant: it should be chosen from measured worker throughput, cache cost, expected post rate, and the target p95 read latency. If a normal author has 9,999 followers but posts extremely often, a rate- or fan-out-cost-based policy may move them into pull mode earlier.

The celebrity path is therefore:

```text
celebrity post -> durable author timeline -> one queue event
reader feed    -> cached ordinary entries
              + recent celebrity timelines
              -> deduplicate -> rank -> top 20
```

This bounds write amplification by the number of celebrity authors’ timelines rather than their audience size. The cost moves to reads only for users who follow those authors, which is the desirable trade-off.

## 7. Caching, queueing, sharding, and replication

The feed cache is a derived read model. A per-reader list or sorted set stores post IDs and a score. Sorted sets make top-K reads natural; a bounded list is cheaper for a simple chronological feed. Cache entries have a maximum length and TTL. Post bodies can be cached separately to avoid repeating shard reads.

The queue smooths spikes between post writes and fan-out workers. Consumer groups partition work by author or follower range. Workers batch cache writes, use bounded concurrency, and measure queue age. Backpressure should slow or reject optional fan-out work before it harms durable post writes. A DLQ retains events that fail permanently.

The DB router sends post and graph writes to shard primaries. Feed reads can use replicas when replica lag is within the freshness budget. A read-after-write user experience can temporarily overlay the author’s own recent posts from the primary or request-local write buffer. Replica lag is exposed as a metric; if it exceeds a threshold, the service falls back to a primary or returns a stale marker.

The cache and DB are not updated as one distributed transaction. Correctness comes from the source-of-truth DB, idempotent events, rebuild jobs, and read-time filtering. A periodic reconciliation job compares recent posts and cache entries and repairs missing fan-out.

## 8. Failure modes and mitigations

| Failure | Effect | Mitigation |
|---|---|---|
| Cache miss storm | Many readers hit shards simultaneously | Request coalescing, TTL jitter, stale-while-revalidate, per-key single flight, circuit breaker |
| Queue lag | New posts arrive late in ordinary feeds | Monitor queue age, autoscale consumers, batch writes, prioritize active readers, use pull fallback for recent posts |
| Shard hot key | Celebrity or viral author overloads one shard | Salt/hot-key fan-out, author timeline buckets, dedicated celebrity path, bounded per-request reads |
| Worker crash or duplicate delivery | Missing or repeated feed entries | Durable queue, retries, idempotency by post ID, DLQ, reconciliation |
| Replica lag | Feed omits newly committed posts | Lag-aware routing, primary fallback, local write overlay, freshness SLO |
| Cache outage | Feed reads become expensive or unavailable | Circuit breaker, degraded pull mode, bounded query fan-out, rate limits, cache rebuild |
| Ranking service outage | No ranked response | Local recency fallback, cached scores, timeout and bulkhead around ML service |
| Malicious follow/post burst | Resource exhaustion | JWT/RBAC, per-user and per-IP limits, bounded body size, queue backpressure |

## 9. Ranking evolution

The simple score is explainable and can be computed in the feed service. If ranking becomes ML-driven, candidate generation should remain separate from ranking. Push and pull paths produce a candidate set; a feature service supplies author affinity, freshness, engagement, quality, and safety signals; a ranking service scores candidates under a strict timeout. The feed service falls back to the deterministic score if the model or feature store fails.

Model version, feature freshness, score, and explanation metadata should be attached to the response or debug log, not hidden in an opaque cache. Cache keys must include the model/rank version where scores are materialized. Offline evaluation, online A/B experiments, fairness/safety constraints, and feedback-loop monitoring become additional platform concerns.

## 10. Trade-offs

- Push optimizes read latency and predictable fan-out reads, at the cost of storage, write amplification, queue work, and difficult celebrity handling.
- Pull minimizes write cost and keeps reads fresh, at the cost of read fan-out, shard pressure, and latency variance.
- Hybrid gives the best general balance but adds strategy classification, two retrieval paths, merge/deduplication logic, and more complicated observability.
- Cache-aside improves scale and availability but permits staleness and requires repair mechanisms.
- Replica reads reduce primary load but introduce freshness uncertainty.
- A bounded top-20 response protects latency but needs cursor-based pagination for complete timelines.
- Deterministic ranking is cheap and explainable; ML ranking improves relevance but adds feature, serving, experimentation, and failure dependencies.

## 11. Capacity and observability targets

Track p50/p95/p99 feed latency by mode and followee count; cache hit ratio and miss coalescing; queue depth, oldest event age, retry/DLQ rate; fan-out writes per post; celebrity pull candidates; shard CPU/latency/hot-key counts; replica lag; ranking fallback rate; and 401/403/429 responses. Correlate every API request, queue event, worker attempt, and DB/cache operation with request and trace IDs. The first capacity experiment is the included `FeedBenchmark`, which measures pull latency for 10, 100, and 1,000 followees; production load tests should repeat it with realistic post histories, cache hit ratios, and concurrent readers.
