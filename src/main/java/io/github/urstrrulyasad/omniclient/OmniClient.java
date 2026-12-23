package io.github.urstrrulyasad.omniclient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.urstrrulyasad.omniclient.transport.*;
import org.springframework.http.HttpMethod;
import java.io.*;
import java.net.*;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * Synchronous outbound facade. Routes exactly once before a network call, never replays on another protocol.
 * An operation and its credentials must be configured by trusted application code.
 */
public final class OmniClient implements AutoCloseable {
    private final int apacheThreshold, webThreshold, grpcThreshold, maxRequest, maxResponse;
    private final Duration timeout;
    private final TargetPolicy targets;
    private final ObjectMapper mapper;
    private final BuiltInTransports builtIns;
    private final Map<String,HttpTransport> transports;
    private final ThreadPoolExecutor executor;

    public OmniClient(OmniProperties p) { this(p, List.of()); }
    public OmniClient(OmniProperties p, List<HttpTransport> custom) {
        p.validate();
        targets = new TargetPolicy(p);
        apacheThreshold = p.getApacheThresholdBytes(); webThreshold = p.getWebThresholdBytes();
        grpcThreshold = p.getGrpcThresholdBytes(); maxRequest = p.getMaxRequestBytes();
        maxResponse = p.getMaxResponseBytes(); timeout = p.getTimeout();
        mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        builtIns = new BuiltInTransports(p);
        Map<String,HttpTransport> adapters = new HashMap<>();
        try {
            for (var t : builtIns.adapters()) adapters.put(t.id(),t);
            for (var t : custom) {
                String id = normalize(t.id());
                if (Arrays.stream(Transport.values()).anyMatch(v -> v.name().equals(id)) || adapters.putIfAbsent(id,t) != null)
                    throw new IllegalArgumentException("Reserved or duplicate transport ID");
            }
        } catch (RuntimeException ex) {
            try { builtIns.close(); } catch (IOException close) { ex.addSuppressed(close); }
            throw ex;
        }
        transports = Map.copyOf(adapters);
        executor = new ThreadPoolExecutor(p.getMaxConcurrency(), p.getMaxConcurrency(), 30, TimeUnit.SECONDS,
                new SynchronousQueue<>(), r -> {
            Thread t = new Thread(r,"omni-client-worker"); t.setDaemon(true); return t;
        });
        executor.allowCoreThreadTimeOut(true);
    }
    public <Q,R> OmniResponse<R> send(Operation<Q,R> op, Q payload) {
        return send(op,payload,Map.of(),Transport.AUTO,0);
    }
    public <Q,R> OmniResponse<R> send(Operation<Q,R> op, Q payload, Map<String,List<String>> headers,
                                     Transport preference, long expectedResponseBytes) {
        return send(op,payload,headers,preference.name(),expectedResponseBytes);
    }
    public <Q,R> OmniResponse<R> send(Operation<Q,R> op, Q payload, Map<String,List<String>> headers,
                                     String preference, long expectedResponseBytes) {
        Objects.requireNonNull(op);
        String selected;
        Map<String,List<String>> safeHeaders;
        byte[] serialized;
        try {
            selected = normalize(preference);
            safeHeaders = Headers.validate(headers);
            if (expectedResponseBytes < 0) throw new IllegalArgumentException("Negative response estimate");
            // For a gRPC-only operation, the binding measures protobuf bytes directly.
            serialized = op.uri() == null || selected.equals("GRPC") ? new byte[0] : serialize(payload);
        } catch (LimitExceeded ex) {
            return fail("NONE",Failure.TOO_LARGE,0);
        } catch (Exception ex) {
            return fail("NONE",Failure.INVALID_REQUEST,0);
        }
        long size = serialized.length;
        if (selected.equals("AUTO")) {
            long metric = Math.max(size,expectedResponseBytes);
            selected = op.uri() == null || (op.grpc() != null && metric >= grpcThreshold) ? "GRPC" :
                    metric >= webThreshold ? "WEB_CLIENT" : metric >= apacheThreshold ? "APACHE" :
                            transports.containsKey("REST_CLIENT") ? "REST_CLIENT" : "JDK";
        }
        final String route = selected;
        if (route.equals("GRPC")) {
            if (op.grpc() == null) return fail(route,Failure.UNSUPPORTED,size);
            return execute(route,size,() -> op.grpc().call(payload,safeHeaders,timeout,maxRequest,maxResponse,size));
        }
        HttpTransport adapter = transports.get(route);
        if (adapter == null || op.uri() == null) return fail(route,Failure.UNSUPPORTED,size);
        if (!targets.allows(op.uri())) return fail(route,Failure.BLOCKED_TARGET,size);
        if ((op.method().equals(HttpMethod.GET) || op.method().equals(HttpMethod.HEAD)) && payload != null)
            return fail(route,Failure.INVALID_REQUEST,size);
        var httpHeaders = new TreeMap<String,List<String>>(String.CASE_INSENSITIVE_ORDER);
        httpHeaders.putAll(safeHeaders);
        if (payload != null) httpHeaders.putIfAbsent("Content-Type",List.of(payload instanceof byte[]
                ? "application/octet-stream" : payload instanceof String ? "text/plain; charset=UTF-8" : "application/json"));
        WireRequest req = new WireRequest(op.method(),op.uri(),Headers.copy(httpHeaders),serialized,timeout,maxResponse);
        return execute(route,size,() -> decode(route,adapter.exchange(req),op.responseType(),size));
    }
    /** Available HTTP adapters on this classpath; gRPC availability is operation-specific. */
    public Set<String> availableHttpTransports() { return transports.keySet(); }

    private byte[] serialize(Object payload) throws IOException {
        if (payload == null) return new byte[0];
        if (payload instanceof byte[] bytes) {
            if (bytes.length > maxRequest) throw new LimitExceeded();
            return bytes.clone();
        }
        if (payload instanceof String s) {
            if (s.length() > maxRequest) throw new LimitExceeded();
            byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > maxRequest) throw new LimitExceeded();
            return bytes;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.min(maxRequest,8192));
        try {
            mapper.writeValue(new OutputStream() {
                public void write(int b) throws IOException { ensure(1); bytes.write(b); }
                public void write(byte[] b,int off,int len) throws IOException { ensure(len); bytes.write(b,off,len); }
                private void ensure(int n) throws LimitExceeded {
                    if (n > maxRequest - bytes.size()) throw new LimitExceeded();
                }
            },payload);
        } catch (IOException e) {
            for (Throwable t = e; t != null; t = t.getCause()) if (t instanceof LimitExceeded) throw new LimitExceeded();
            throw e;
        }
        return bytes.toByteArray();
    }
    private static final class LimitExceeded extends IOException {}
    private <R> OmniResponse<R> decode(String route, WireResponse wire, Class<R> type, long size) {
        int status = wire.status();
        byte[] raw = wire.body();
        Failure failure = wire.oversized() || raw.length > maxResponse ? Failure.TOO_LARGE :
                status < 200 || status >= 300 ? Failure.HTTP_STATUS : Failure.NONE;
        if (failure == Failure.TOO_LARGE) raw = new byte[0];
        R body = null;
        if (failure == Failure.NONE && raw.length > 0 && type != Void.class) {
            try {
                body = type == byte[].class ? type.cast(raw.clone()) : type == String.class ?
                        type.cast(new String(raw,StandardCharsets.UTF_8)) : mapper.readValue(raw,type);
            } catch (IOException | RuntimeException ex) { failure = Failure.DECODE; }
        }
        return new OmniResponse<>(route,status,null,status,body,raw,wire.headers(),failure,size);
    }
    private <R> OmniResponse<R> execute(String route,long size,Callable<OmniResponse<R>> work) {
        Future<OmniResponse<R>> f;
        try { f = executor.submit(work); }
        catch (RejectedExecutionException ex) { return fail(route,Failure.OVERLOADED,size); }
        try { return f.get(timeout.toNanos(),TimeUnit.NANOSECONDS); }
        catch (TimeoutException ex) { f.cancel(true); return fail(route,Failure.TIMEOUT,size); }
        catch (InterruptedException ex) { f.cancel(true); Thread.currentThread().interrupt(); return fail(route,Failure.IO,size); }
        catch (ExecutionException ex) {
            for (Throwable t = ex.getCause(); t != null; t = t.getCause())
                if (t instanceof SocketTimeoutException || t instanceof HttpTimeoutException || t instanceof TimeoutException)
                    return fail(route,Failure.TIMEOUT,size);
            return fail(route,Failure.IO,size);
        }
    }
    private static String normalize(String id) {
        if (id == null || !id.matches("[A-Za-z][A-Za-z0-9_-]{0,63}"))
            throw new IllegalArgumentException("Invalid transport ID");
        return id.toUpperCase(Locale.ROOT);
    }
    private static <R> OmniResponse<R> fail(String route,Failure failure,long bytes) {
        return new OmniResponse<>(route,null,null,null,null,null,Map.of(),failure,bytes);
    }
    @Override public void close() throws IOException {
        executor.shutdownNow();
        builtIns.close();
    }
}
