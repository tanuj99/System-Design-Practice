package secureplatform.http;

import com.sun.net.httpserver.HttpExchange;
import secureplatform.auth.JwtService;

public final class AuthMiddleware {
    private final JwtService jwt;
    public AuthMiddleware(JwtService jwt) { this.jwt = jwt; }
    public JwtService.Claims require(HttpExchange exchange) { String header = exchange.getRequestHeaders().getFirst("Authorization"); if (header == null || !header.startsWith("Bearer ")) throw new SecurityException("Authentication required"); return jwt.verify(header.substring(7), false); }
}
