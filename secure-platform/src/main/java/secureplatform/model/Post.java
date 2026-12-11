package secureplatform.model;

import java.time.Instant;

public final class Post {
    private final String id, authorId, content; private final Instant createdAt;
    public Post(String id, String authorId, String content, Instant createdAt) { this.id=id; this.authorId=authorId; this.content=content; this.createdAt=createdAt; }
    public String id() { return id; } public String authorId() { return authorId; } public String content() { return content; } public Instant createdAt() { return createdAt; }
}
