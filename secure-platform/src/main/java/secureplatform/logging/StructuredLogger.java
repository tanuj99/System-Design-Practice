package secureplatform.logging;

import java.time.Instant; import java.util.UUID;

public final class StructuredLogger {
    public String requestId() { return UUID.randomUUID().toString(); }
    public void request(String requestId, String traceId, String method, String path, int status, long durationNanos) { System.out.println("{\"ts\":\"" + Instant.now() + "\",\"event\":\"http_request\",\"requestId\":\"" + requestId + "\",\"traceId\":\"" + traceId + "\",\"method\":\"" + method + "\",\"path\":\"" + path + "\",\"status\":" + status + ",\"durationNanos\":" + durationNanos + "}"); }
    public void security(String event, String requestId, String detail) { System.out.println("{\"ts\":\"" + Instant.now() + "\",\"event\":\"security_" + event + "\",\"requestId\":\"" + requestId + "\",\"detail\":\"" + detail.replace("\"", "'") + "\"}"); }
}
