package secureplatform;

import secureplatform.http.SecurePlatformServer;

public final class Main { public static void main(String[] args) throws Exception { String secret = System.getenv().getOrDefault("JWT_SECRET", "development-only-secret-change-me-32-chars"); try (SecurePlatformServer server = new SecurePlatformServer(8080, secret)) { server.start(); System.out.println("secure-platform listening on http://localhost:" + server.port()); Thread.currentThread().join(); } } }
