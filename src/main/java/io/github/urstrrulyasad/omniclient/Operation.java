package io.github.urstrrulyasad.omniclient;

import io.github.urstrrulyasad.omniclient.grpc.GrpcBinding;
import org.springframework.http.HttpMethod;
import java.net.URI;
import java.util.Objects;

/** One logical operation, with an explicitly paired REST endpoint and/or unary RPC. */
public record Operation<Q,R>(String name, HttpMethod method, URI uri,
        Class<R> responseType, GrpcBinding<Q,R> grpc) {
    public Operation {
        Objects.requireNonNull(name);
        Objects.requireNonNull(responseType);
        if ((uri == null) != (method == null) || (uri == null && grpc == null))
            throw new IllegalArgumentException("Configure at least one complete endpoint");
    }
    public static <Q,R> Operation<Q,R> http(String name, HttpMethod method, URI uri, Class<R> responseType) {
        return new Operation<>(name, method, uri, responseType, null);
    }
}
