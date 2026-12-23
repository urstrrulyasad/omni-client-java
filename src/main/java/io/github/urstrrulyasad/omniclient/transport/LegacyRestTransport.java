package io.github.urstrrulyasad.omniclient.transport;

import io.github.urstrrulyasad.omniclient.OmniProperties;
import java.net.http.HttpClient;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestTemplate;

/** Actual RestTemplate adapter backed by the same no-redirect, JDK HTTP client as modern RestClient. */
final class LegacyRestTransport implements HttpTransport {
    private final RestTemplate client;
    LegacyRestTransport(OmniProperties p,HttpClient jdk) {
        client = new RestTemplate(new PortableJdkRequestFactory(jdk,p.getTimeout()));
        // Every final HTTP status should reach the same raw-response handler.
        client.setErrorHandler(new DefaultResponseErrorHandler() {
            @Override public boolean hasError(ClientHttpResponse response) { return false; }
        });
    }
    public String id() { return "REST_TEMPLATE"; }
    public WireResponse exchange(WireRequest r) {
        return client.execute(r.uri(),r.method(),req -> {
            r.headers().forEach((k,vs) -> vs.forEach(v -> req.getHeaders().add(k,v)));
            if (r.body().length > 0) req.getBody().write(r.body());
        },resp -> WireResponse.read(SpringStatus.blocking(resp),SpringStatus.headers(resp.getHeaders()),
                resp.getBody(),r.maxResponseBytes()));
    }
}
