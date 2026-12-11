package secureplatform.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import secureplatform.auth.*;
import secureplatform.events.TraceEventBus;
import secureplatform.feed.*;
import secureplatform.logging.StructuredLogger;
import secureplatform.metrics.Metrics;
import secureplatform.model.*;
import secureplatform.ratelimit.PerUserRateLimiter;
import secureplatform.resilience.CircuitBreaker;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public final class SecurePlatformServer implements AutoCloseable {
    private final HttpServer server; private final UserStore users = new UserStore(new PasswordHasher()); private final PasswordHasher passwords = new PasswordHasher(); private final JwtService jwt; private final AuthMiddleware auth; private final RbacMiddleware rbac = new RbacMiddleware(); private final PerUserRateLimiter postLimiter = new PerUserRateLimiter(5, 5d / 60); private final Map<String, Post> posts = new ConcurrentHashMap<>(); private final SocialGraph graph = new SocialGraph(); private final FeedService feeds; private final Metrics metrics = new Metrics(); private final StructuredLogger logger = new StructuredLogger(); private final CircuitBreaker dbBreaker = new CircuitBreaker(3, Duration.ofSeconds(2)); private final TraceEventBus events;
    public SecurePlatformServer(int port, String secret) throws IOException { jwt = new JwtService(secret, 900, 604800); auth = new AuthMiddleware(jwt); feeds = new FeedService(posts, graph, FeedConfig.fromEnvironment()); events = new TraceEventBus(e -> { logger.security("async_event", e.traceId(), e.type() + " traceId=" + e.traceId()); if ("PostCreated".equals(e.type())) { Post post = posts.get(e.payload()); if (post != null) feeds.onPostCreated(post); } }); server = HttpServer.create(new InetSocketAddress(port), 0); server.createContext("/", this::handle); server.setExecutor(Executors.newCachedThreadPool()); }
    public void start() { server.start(); } public int port() { return server.getAddress().getPort(); } public Metrics metrics() { return metrics; } public void close() { server.stop(0); events.close(); }
    private void handle(HttpExchange ex) throws IOException { long start=System.nanoTime(); String requestId=logger.requestId(); String traceId=ex.getRequestHeaders().getFirst("X-Trace-Id"); if(traceId==null)traceId=UUID.randomUUID().toString(); ex.getResponseHeaders().set("X-Request-Id",requestId); ex.getResponseHeaders().set("X-Trace-Id",traceId); int status=500; try { status=route(ex,traceId,requestId); } catch(SecurityException e) { logger.security("auth_failure",requestId,e.getMessage()); status=e.getMessage().startsWith("Forbidden")?403:401; send(ex,status,Json.object(Json.fieldValue("error",e.getMessage()))); } catch(IllegalArgumentException e) { status=400; send(ex,status,Json.object(Json.fieldValue("error",e.getMessage()))); } catch(Exception e) { status=500; send(ex,status,Json.object(Json.fieldValue("error","internal server error"))); } finally { long elapsed=System.nanoTime()-start; metrics.record(ex.getRequestMethod(),ex.getRequestURI().getPath(),status,elapsed); logger.request(requestId,traceId,ex.getRequestMethod(),ex.getRequestURI().getPath(),status,elapsed); } }
    private int route(HttpExchange ex,String traceId,String requestId) throws IOException { String p=ex.getRequestURI().getPath(), m=ex.getRequestMethod();
        if(m.equals("GET")&&p.equals("/metrics")){send(ex,200,metrics.prometheus());return 200;}
        if(m.equals("POST")&&p.equals("/signup")){String body=body(ex);String email=Json.field(body,"email"),password=Json.field(body,"password");if(email==null||password==null||password.length()<12)throw new IllegalArgumentException("email and password (12+ chars) required");User u=users.create(email,password,Json.field(body,"role"));send(ex,201,Json.object(Json.fieldValue("id",u.id()),Json.fieldValue("email",u.email()),Json.fieldValue("role",u.role())));return 201;}
        if(m.equals("POST")&&p.equals("/login")){String body=body(ex);User u=users.byEmail(Json.field(body,"email"));if(u==null||!passwords.matches(Json.field(body,"password"),u.passwordHash()))throw new SecurityException("Invalid credentials");send(ex,200,Json.object(Json.fieldValue("accessToken",jwt.issue(u.id(),u.role(),false)),Json.fieldValue("refreshToken",jwt.issue(u.id(),u.role(),true))));return 200;}
        if(m.equals("POST")&&p.equals("/refresh")){JwtService.Claims c=jwt.verify(Json.field(body(ex),"refreshToken"),true);User u=users.byId(c.subject());if(u==null)throw new SecurityException("Session revoked");send(ex,200,Json.object(Json.fieldValue("accessToken",jwt.issue(u.id(),u.role(),false))));return 200;}
        if(m.equals("POST")&&p.equals("/follow")){JwtService.Claims c=auth.require(ex);String target=Json.field(body(ex),"userId");if(target==null||users.byId(target)==null)throw new IllegalArgumentException("target user not found");graph.follow(c.subject(),target);send(ex,204,"");return 204;}
        if(m.equals("GET")&&p.equals("/feed")){JwtService.Claims c=auth.require(ex);send(ex,200,feeds.renderJson(c.subject()));return 200;}
        if(m.equals("POST")&&p.equals("/like")){auth.require(ex);String id=Json.field(body(ex),"postId");feeds.like(id);send(ex,204,"");return 204;}
        if(m.equals("POST")&&p.equals("/post")){JwtService.Claims c=auth.require(ex);if(!postLimiter.allow(c.subject())){send(ex,429,Json.object(Json.fieldValue("error","rate limit exceeded")));return 429;}String content=Json.field(body(ex),"content");if(content==null||content.trim().isEmpty())throw new IllegalArgumentException("content required");Post post=new Post(UUID.randomUUID().toString(),c.subject(),content,Instant.now());dbBreaker.execute(()->{posts.put(post.id(),post);return post;});events.publish("PostCreated",post.id(),traceId);send(ex,201,Json.object(Json.fieldValue("id",post.id())));return 201;}
        if(m.equals("DELETE")&&p.startsWith("/post/")){JwtService.Claims c=auth.require(ex);rbac.requireRole(ex,c,"admin");String id=p.substring("/post/".length());dbBreaker.execute(()->{posts.remove(id);return id;});send(ex,204,"");return 204;}
        send(ex,404,Json.object(Json.fieldValue("error","not found")));return 404;
    }
    private static String body(HttpExchange ex)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[1024];int n;while((n=ex.getRequestBody().read(buffer))!=-1)out.write(buffer,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}
    private static void send(HttpExchange ex,int status,String value)throws IOException{byte[] bytes=value.getBytes(StandardCharsets.UTF_8);ex.getResponseHeaders().set("Content-Type","application/json");ex.sendResponseHeaders(status,bytes.length);try(OutputStream out=ex.getResponseBody()){out.write(bytes);}}
}
