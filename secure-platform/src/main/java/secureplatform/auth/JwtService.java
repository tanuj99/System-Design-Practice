package secureplatform.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class JwtService {
    private final byte[] secret;
    private final long accessSeconds;
    private final long refreshSeconds;
    public JwtService(String secret, long accessSeconds, long refreshSeconds) {
        if (secret == null || secret.length() < 32) throw new IllegalArgumentException("JWT secret must be at least 32 chars");
        this.secret = secret.getBytes(StandardCharsets.UTF_8); this.accessSeconds = accessSeconds; this.refreshSeconds = refreshSeconds;
    }
    public String issue(String userId, String role, boolean refresh) {
        long now = Instant.now().getEpochSecond(), exp = now + (refresh ? refreshSeconds : accessSeconds);
        String header = enc("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = enc("{\"sub\":\"" + esc(userId) + "\",\"role\":\"" + esc(role) + "\",\"type\":\"" + (refresh ? "refresh" : "access") + "\",\"iat\":" + now + ",\"exp\":" + exp + ",\"jti\":\"" + UUID.randomUUID() + "\"}");
        return header + "." + payload + "." + sign(header + "." + payload);
    }
    public Claims verify(String token, boolean refreshExpected) {
        try {
            String[] p = token.split("\\."); if (p.length != 3) throw new SecurityException("Malformed token");
            String signingInput = p[0] + "." + p[1];
            if (!MessageDigest.isEqual(sign(signingInput).getBytes(StandardCharsets.US_ASCII), p[2].getBytes(StandardCharsets.US_ASCII))) throw new SecurityException("Invalid signature");
            String header = new String(Base64.getUrlDecoder().decode(p[0]), StandardCharsets.UTF_8);
            if (!header.contains("\"alg\":\"HS256\"") || !header.contains("\"typ\":\"JWT\"")) throw new SecurityException("Unsupported JWT header");
            String json = new String(Base64.getUrlDecoder().decode(p[1]), StandardCharsets.UTF_8);
            String type = field(json, "type"), sub = field(json, "sub"), role = field(json, "role");
            long exp = Long.parseLong(field(json, "exp"));
            if (exp <= Instant.now().getEpochSecond() || sub == null || role == null || !((refreshExpected && "refresh".equals(type)) || (!refreshExpected && "access".equals(type)))) throw new SecurityException("Expired or wrong token type");
            return new Claims(sub, role, type, exp);
        } catch (IllegalArgumentException | NullPointerException e) { throw new SecurityException("Invalid token", e); }
    }
    public static final class Claims { private final String subject, role, type; private final long expiresAt; public Claims(String subject,String role,String type,long expiresAt) { this.subject=subject;this.role=role;this.type=type;this.expiresAt=expiresAt; } public String subject(){return subject;} public String role(){return role;} public String type(){return type;} public long expiresAt(){return expiresAt;} }
    private String sign(String input) { try { Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret, "HmacSHA256")); return enc(mac.doFinal(input.getBytes(StandardCharsets.UTF_8))); } catch (Exception e) { throw new IllegalStateException(e); } }
    private static String enc(String s) { return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8)); }
    private static String enc(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    private static String esc(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\""); }
    private static String field(String json, String name) { String needle = "\"" + name + "\":"; int i = json.indexOf(needle); if (i < 0) return null; i += needle.length(); if (json.charAt(i) == '\"') { int j = json.indexOf('\"', i + 1); return json.substring(i + 1, j); } int j = i; while (j < json.length() && ",}".indexOf(json.charAt(j)) < 0) j++; return json.substring(i, j); }
}
