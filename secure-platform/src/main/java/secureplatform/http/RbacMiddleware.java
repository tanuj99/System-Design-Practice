package secureplatform.http;

import com.sun.net.httpserver.HttpExchange;
import secureplatform.auth.JwtService;

public final class RbacMiddleware {
    public JwtService.Claims requireRole(HttpExchange exchange, JwtService.Claims claims, String role) { if (!role.equals(claims.role())) throw new SecurityException("Forbidden: role " + role + " required"); return claims; }
}
