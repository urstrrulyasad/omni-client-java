package io.github.urstrrulyasad.omniclient.transport;

import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.reactive.function.client.ClientResponse;
import java.lang.reflect.Method;
import java.util.*;

/** Bridge Spring 5's HttpStatus and Spring 6/7's HttpStatusCode without linking their incompatible signatures. */
final class SpringStatus {
    private SpringStatus() {}
    private static final StatusReader BLOCKING = reader(ClientHttpResponse.class, "getRawStatusCode", "getStatusCode");
    private static final StatusReader REACTIVE = reader(ClientResponse.class, "rawStatusCode", "statusCode");

    private record StatusReader(Method accessor, Method value) {
        int status(Object response) {
            try {
                Object raw = accessor.invoke(response);
                return value == null ? ((Number) raw).intValue() : ((Number) value.invoke(raw)).intValue();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unsupported Spring status API", e);
            }
        }
    }
    private static StatusReader reader(Class<?> type, String raw, String modern) {
        try { return new StatusReader(type.getMethod(raw), null); }
        catch (NoSuchMethodException ignored) {
            try {
                Method accessor = type.getMethod(modern);
                return new StatusReader(accessor, accessor.getReturnType().getMethod("value"));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unsupported Spring status API",e);
            }
        }
    }
    static int blocking(ClientHttpResponse response) { return BLOCKING.status(response); }
    static int reactive(ClientResponse response) { return REACTIVE.status(response); }
    static Map<String,List<String>> headers(HttpHeaders h) {
        Map<String,List<String>> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        // forEach is available on Spring 5's MultiValueMap and Spring 7's distinct HttpHeaders.
        h.forEach((k,v) -> out.put(k,List.copyOf(v)));
        return out;
    }
    static boolean present(String name) {
        try { Class.forName(name,false,SpringStatus.class.getClassLoader()); return true; }
        catch (ClassNotFoundException | LinkageError ex) { return false; }
    }
}
