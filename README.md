# System-Design-Practice

Assignments 11–12 are implemented in [`secure-platform`](secure-platform/README.md): JWT auth, RBAC, token-bucket rate limiting, circuit breaking, structured observability, and pull/push/hybrid ranked feeds.

Run the complete capstone from `secure-platform` with:

```bash
mkdir -p out
javac -d out $(find src/main/java src/test/java -name '*.java')
java -cp out secureplatform.SecurityComponentsTest
java -cp out secureplatform.FeedServiceTest
java -cp out secureplatform.FeedBenchmark
java -cp out secureplatform.Main
```

The capstone design is documented in [`docs/12-feed-hld.md`](docs/12-feed-hld.md). Set `FEED_MODE` to `PULL`, `PUSH`, or `HYBRID` and configure the celebrity threshold and ranking weights through environment variables.
