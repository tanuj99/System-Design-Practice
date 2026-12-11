package secureplatform.model;

public final class User {
    private final String id, email, passwordHash, role;
    public User(String id, String email, String passwordHash, String role) { this.id=id; this.email=email; this.passwordHash=passwordHash; this.role=role; }
    public String id() { return id; } public String email() { return email; } public String passwordHash() { return passwordHash; } public String role() { return role; }
}
