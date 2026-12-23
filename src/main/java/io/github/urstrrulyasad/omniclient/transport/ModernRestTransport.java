package io.github.urstrrulyasad.omniclient.transport;

import io.github.urstrrulyasad.omniclient.OmniProperties;
import java.net.http.HttpClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Loaded only if Spring's RestClient and JDK request factory are available (Framework 6.1+). */
final class ModernRestTransport implements HttpTransport {
    private final RestClient client;
    ModernRestTransport(OmniProperties p, HttpClient jdk) {
        var factory = new JdkClientHttpRequestFactory(jdk);
        factory.setReadTimeout(p.getTimeout());
        client = RestClient.builder().requestFactory(factory).build();
    }
    public String id() { return "REST_CLIENT"; }
    public WireResponse exchange(WireRequest r) {
        var b = client.method(r.method()).uri(r.uri()).headers(h -> r.headers().forEach((k,vs) -> vs.forEach(v -> h.add(k,v))));
        if (r.body().length > 0) b.body(r.body());
        return b.exchange((req,resp) -> WireResponse.read(SpringStatus.blocking(resp),
                SpringStatus.headers(resp.getHeaders()),resp.getBody(),r.maxResponseBytes()));
    }
}
