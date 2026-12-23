package io.github.urstrrulyasad.omniclient.transport;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import java.io.*;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/**
 * A small JDK-backed request factory usable by RestTemplate on Spring 5, 6 and 7.
 * The response proxy bridges the changed getStatusCode return type; it does not translate
 * Java EE / Jakarta namespaces. All response bodies remain streaming until the bounded extractor reads them.
 */
final class PortableJdkRequestFactory implements ClientHttpRequestFactory {
    private final HttpClient client;
    private final Duration timeout;
    PortableJdkRequestFactory(HttpClient client,Duration timeout) { this.client=client; this.timeout=timeout; }
    @Override public ClientHttpRequest createRequest(URI uri,HttpMethod method) {
        return new Request(uri,method);
    }
    private final class Request implements ClientHttpRequest {
        private final URI uri;
        private final HttpMethod method;
        private final HttpHeaders headers = new HttpHeaders();
        private final Map<String,Object> attributes = new HashMap<>();
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();
        private boolean executed;
        Request(URI uri,HttpMethod method) { this.uri=uri; this.method=method; }
        public URI getURI() { return uri; }
        public HttpMethod getMethod() { return method; }
        // Spring 5 requires this; newer versions use getMethod().
        public String getMethodValue() { return method.name(); }
        public Map<String,Object> getAttributes() { return attributes; }
        public HttpHeaders getHeaders() { return headers; }
        public OutputStream getBody() { return body; }
        public ClientHttpResponse execute() throws IOException {
            if (executed) throw new IOException("Request already executed");
            executed=true;
            var b=HttpRequest.newBuilder(uri).timeout(timeout);
            headers.forEach((k,vs) -> {
                // Framing is owned by JDK. The public facade already rejects caller-set framing headers.
                if (!k.equalsIgnoreCase("Content-Length") && !k.equalsIgnoreCase("Transfer-Encoding"))
                    vs.forEach(v -> b.header(k,v));
            });
            byte[] payload=body.toByteArray();
            HttpResponse<InputStream> response;
            try {
                response=client.send(b.method(method.name(),payload.length==0
                        ? HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofByteArray(payload)).build(),
                        HttpResponse.BodyHandlers.ofInputStream());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Interrupted HTTP request");
            }
            return adapt(response);
        }
    }
    private static ClientHttpResponse adapt(HttpResponse<InputStream> response) {
        HttpHeaders headers=new HttpHeaders();
        response.headers().map().forEach((k,vs) -> vs.forEach(v -> headers.add(k,v)));
        return (ClientHttpResponse)Proxy.newProxyInstance(ClientHttpResponse.class.getClassLoader(),
                new Class<?>[]{ClientHttpResponse.class},(proxy,method,args) -> switch(method.getName()) {
                    case "getRawStatusCode" -> response.statusCode();
                    case "getStatusCode" -> method.getReturnType().getMethod("valueOf",int.class)
                            .invoke(null,response.statusCode());
                    case "getStatusText" -> "";
                    case "getHeaders" -> headers;
                    case "getBody" -> response.body();
                    case "close" -> { try { response.body().close(); } catch (IOException ignored) {} yield null; }
                    case "toString" -> "OmniJdkResponse[status="+response.statusCode()+"]";
                    case "equals" -> proxy==args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> throw new UnsupportedOperationException("Unknown response method: "+method.getName());
                });
    }
}
