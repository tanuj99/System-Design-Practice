package secureplatform.events;

import java.util.concurrent.ExecutorService; import java.util.concurrent.Executors; import java.util.function.Consumer;

public final class TraceEventBus implements AutoCloseable {
    private final ExecutorService executor = Executors.newFixedThreadPool(2); private final Consumer<TraceEvent> consumer;
    public TraceEventBus(Consumer<TraceEvent> consumer) { this.consumer = consumer; }
    public void publish(String type, String payload, String traceId) { executor.submit(() -> consumer.accept(new TraceEvent(type, payload, traceId))); }
    public static final class TraceEvent { private final String type,payload,traceId; public TraceEvent(String type,String payload,String traceId){this.type=type;this.payload=payload;this.traceId=traceId;} public String type(){return type;} public String payload(){return payload;} public String traceId(){return traceId;} }
    public void close() { executor.shutdown(); }
}
