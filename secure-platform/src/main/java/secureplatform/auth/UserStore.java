package secureplatform.auth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import secureplatform.model.User;

public final class UserStore {
    private final Map<String, User> byEmail = new ConcurrentHashMap<>();
    private final Map<String, User> byId = new ConcurrentHashMap<>();
    private final PasswordHasher hasher;
    public UserStore(PasswordHasher hasher) { this.hasher = hasher; }
    public synchronized User create(String email, String password, String requestedRole) {
        String normalized = email.toLowerCase(); if (byEmail.containsKey(normalized)) throw new IllegalArgumentException("Email already registered");
        String role = requestedRole == null || requestedRole.trim().isEmpty() ? "user" : requestedRole;
        if (!role.equals("user")) throw new SecurityException("Signup cannot assign privileged roles");
        User user = new User(UUID.randomUUID().toString(), normalized, hasher.hash(password), role); byEmail.put(normalized, user); byId.put(user.id(), user); return user;
    }
    public User byEmail(String email) { return byEmail.get(email.toLowerCase()); }
    public User byId(String id) { return byId.get(id); }
}
