package secureplatform.metrics;

import java.util.Map; import java.util.concurrent.ConcurrentHashMap; import java.util.concurrent.atomic.LongAdder;

public final class Metrics {
    private final ConcurrentHashMap<String, LongAdder> counts = new ConcurrentHashMap<>(); private final ConcurrentHashMap<String, LongAdder> nanos = new ConcurrentHashMap<>();
    public void record(String method, String path, int status, long elapsed) { String key = method + " " + path + " " + status; counts.computeIfAbsent(key, k -> new LongAdder()).increment(); nanos.computeIfAbsent(method + " " + path, k -> new LongAdder()).add(elapsed); }
    public String prometheus() { StringBuilder b = new StringBuilder("# TYPE http_requests_total counter\n"); for (Map.Entry<String, LongAdder> e : counts.entrySet()) b.append("http_requests_total{request=\"").append(e.getKey().replace("\"", "'")).append("\"} ").append(e.getValue()).append('\n'); b.append("# TYPE http_request_duration_nanos_total counter\n"); for (Map.Entry<String, LongAdder> e : nanos.entrySet()) b.append("http_request_duration_nanos_total{request=\"").append(e.getKey()).append("\"} ").append(e.getValue()).append('\n'); return b.toString(); }
}
