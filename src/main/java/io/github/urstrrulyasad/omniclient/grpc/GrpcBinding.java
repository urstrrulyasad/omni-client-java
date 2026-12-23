package io.github.urstrrulyasad.omniclient.grpc;

import com.google.protobuf.MessageLite;
import io.github.urstrrulyasad.omniclient.*;
import io.grpc.*;
import io.grpc.stub.ClientCalls;
import io.grpc.stub.MetadataUtils;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/** Explicit trusted RPC endpoint and DTO/protobuf mapping. Channel lifecycle belongs to the application. */
public final class GrpcBinding<Q,R> {
    private final Channel channel;
    private final MethodDescriptor<? extends MessageLite,? extends MessageLite> method;
    private final Function<Q,? extends MessageLite> encode;
    private final Function<MessageLite,R> decode;
    private final Set<String> allowedHeaders;

    private <P extends MessageLite,S extends MessageLite> GrpcBinding(Channel channel,
            MethodDescriptor<P,S> method, Function<Q,P> encode, Function<S,R> decode, Set<String> allowedHeaders) {
        this.channel = Objects.requireNonNull(channel);
        this.method = Objects.requireNonNull(method);
        if (method.getType() != MethodDescriptor.MethodType.UNARY)
            throw new IllegalArgumentException("Only unary RPCs are supported");
        this.encode = Objects.requireNonNull(encode);
        Objects.requireNonNull(decode);
        this.decode = m -> decode.apply(cast(m));
        this.allowedHeaders = Set.copyOf(allowedHeaders);
        for (String key : this.allowedHeaders) {
            if (!key.matches("[a-z0-9_.-]+") || key.startsWith("grpc-") || key.endsWith("-bin"))
                throw new IllegalArgumentException("Invalid ASCII metadata name");
        }
    }
    @SuppressWarnings("unchecked") private static <T> T cast(Object x) { return (T) x; }
    public static <Q,R,P extends MessageLite,S extends MessageLite> GrpcBinding<Q,R> unary(
            Channel channel, MethodDescriptor<P,S> method, Function<Q,P> encode,
            Function<S,R> decode, Set<String> allowedHeaders) {
        return new GrpcBinding<>(channel, method, encode, decode, allowedHeaders);
    }
    public OmniResponse<R> call(Q payload, Map<String,List<String>> headers, Duration timeout,
                               int maxRequest, int maxResponse, long requestBytes) {
        Metadata metadata = new Metadata();
        for (var e : headers.entrySet()) {
            String k = e.getKey().toLowerCase(Locale.ROOT);
            if (!allowedHeaders.contains(k))
                return result(null, null, null, null, Failure.INVALID_REQUEST, requestBytes);
            for (String v : e.getValue()) metadata.put(Metadata.Key.of(k, Metadata.ASCII_STRING_MARSHALLER), v);
        }
        final MessageLite proto;
        try { proto = Objects.requireNonNull(encode.apply(payload)); }
        catch (RuntimeException ex) { return result(null,null,null,null,Failure.INVALID_REQUEST,requestBytes); }
        if (proto.getSerializedSize() > maxRequest)
            return result(null,null,null,null,Failure.TOO_LARGE,requestBytes);
        var receivedHeaders = new AtomicReference<Metadata>();
        var receivedTrailers = new AtomicReference<Metadata>();
        Channel withMetadata = ClientInterceptors.intercept(channel, MetadataUtils.newAttachHeadersInterceptor(metadata),
                MetadataUtils.newCaptureMetadataInterceptor(receivedHeaders, receivedTrailers));
        CallOptions options = CallOptions.DEFAULT.withDeadlineAfter(timeout.toNanos(), TimeUnit.NANOSECONDS)
                .withMaxInboundMessageSize(maxResponse).withMaxOutboundMessageSize(maxRequest);
        final MessageLite reply;
        try {
            reply = ClientCalls.blockingUnaryCall(withMetadata, cast(method), options, proto);
        } catch (StatusRuntimeException ex) {
            Status.Code code = ex.getStatus().getCode();
            return result(code, null, null, merge(receivedHeaders.get(), ex.getTrailers()),
                    code == Status.Code.DEADLINE_EXCEEDED ? Failure.TIMEOUT : Failure.GRPC_STATUS,
                    proto.getSerializedSize());
        }
        if (reply.getSerializedSize() > maxResponse)
            return result(Status.Code.OK,null,null,merge(receivedHeaders.get(), receivedTrailers.get()),Failure.TOO_LARGE,proto.getSerializedSize());
        byte[] raw = reply.toByteArray();
        try { return result(Status.Code.OK, decode.apply(reply), raw, merge(receivedHeaders.get(), receivedTrailers.get()), Failure.NONE, proto.getSerializedSize()); }
        catch (RuntimeException ex) { return result(Status.Code.OK,null,raw,merge(receivedHeaders.get(), receivedTrailers.get()),Failure.DECODE,proto.getSerializedSize()); }
    }
    private static Map<String,List<String>> merge(Metadata headers, Metadata trailers) {
        var out = new HashMap<String,List<String>>();
        for (var metadata : new Metadata[]{headers, trailers}) {
            metadataMap(metadata).forEach((k,v) -> out.computeIfAbsent(k, key -> new ArrayList<>()).addAll(v));
        }
        return out;
    }
    private static Map<String,List<String>> metadataMap(Metadata metadata) {
        if (metadata == null) return Map.of();
        Map<String,List<String>> out = new HashMap<>();
        for (String name : metadata.keys()) {
            if (!name.endsWith("-bin")) {
                var values = metadata.getAll(Metadata.Key.of(name, Metadata.ASCII_STRING_MARSHALLER));
                List<String> list = new ArrayList<>();
                if (values != null) values.forEach(list::add);
                out.put(name,list);
            }
        }
        return out;
    }
    private OmniResponse<R> result(Status.Code code, R body, byte[] raw, Map<String,List<String>> headers,
                                   Failure failure, long bytes) {
        return new OmniResponse<>("GRPC", null, code == null ? null : code.value(),
                code == null ? null : httpEquivalent(code), body, raw, headers, failure, bytes);
    }
    private static int httpEquivalent(Status.Code c) {
        return switch(c) {
            case OK -> 200; case CANCELLED -> 499; case INVALID_ARGUMENT, FAILED_PRECONDITION, OUT_OF_RANGE -> 400;
            case DEADLINE_EXCEEDED -> 504; case NOT_FOUND -> 404; case ALREADY_EXISTS, ABORTED -> 409;
            case PERMISSION_DENIED -> 403; case RESOURCE_EXHAUSTED -> 429; case UNIMPLEMENTED -> 501;
            case UNAVAILABLE -> 503; case UNAUTHENTICATED -> 401; default -> 500;
        };
    }
}
