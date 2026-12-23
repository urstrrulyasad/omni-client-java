package io.github.urstrrulyasad.omniclient.transport;

import java.net.http.*;
import java.util.*;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.web.reactive.function.client.WebClient;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.impl.classic.*;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.util.Timeout;
import io.github.urstrrulyasad.omniclient.OmniProperties;

public final class BuiltInTransports implements AutoCloseable {
    private final CloseableHttpClient apache;
    private final HttpClient jdk;
    private final List<HttpTransport> builtIns;
    private final WebClient web;
    public BuiltInTransports(OmniProperties p) {
        jdk = HttpClient.newBuilder().connectTimeout(p.getConnectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        web = WebClient.builder().clientConnector(WebConnectors.create(p,jdk))
                .codecs(c -> c.defaultCodecs().maxInMemorySize(p.getMaxResponseBytes())).build();
        var adapters = new ArrayList<HttpTransport>();
        adapters.add(adapter("JDK", this::jdk));
        adapters.add(adapter("WEB_CLIENT", this::web));
        adapters.add(adapter("APACHE", this::apache));
        if (SpringStatus.present("org.springframework.web.client.RestTemplate")
                && SpringStatus.present("org.springframework.web.client.DefaultResponseErrorHandler"))
            adapters.add(new LegacyRestTransport(p,jdk));
        if (SpringStatus.present("org.springframework.web.client.RestClient")
                && SpringStatus.present("org.springframework.http.client.JdkClientHttpRequestFactory"))
            adapters.add(new ModernRestTransport(p,jdk));
        builtIns = List.copyOf(adapters);
        apache = HttpClients.custom().disableAutomaticRetries().disableRedirectHandling()
                .disableCookieManagement().disableContentCompression()
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectTimeout(Timeout.ofMilliseconds(p.getConnectTimeout().toMillis()))
                        .setConnectionRequestTimeout(Timeout.ofMilliseconds(p.getTimeout().toMillis()))
                        .setResponseTimeout(Timeout.ofMilliseconds(p.getTimeout().toMillis())).build()).build();
    }
    public List<HttpTransport> adapters() {
        return builtIns;
    }
    @FunctionalInterface private interface Call { WireResponse run(WireRequest r) throws Exception; }
    private static HttpTransport adapter(String name, Call call) {
        return new HttpTransport() {
            public String id() { return name; }
            public WireResponse exchange(WireRequest r) throws Exception { return call.run(r); }
        };
    }
    private WireResponse jdk(WireRequest r) throws Exception {
        var b = HttpRequest.newBuilder(r.uri()).timeout(r.timeout());
        r.headers().forEach((k,vs) -> vs.forEach(v -> b.header(k,v)));
        var resp = jdk.send(b.method(r.method().name(), r.body().length == 0
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(r.body())).build(),
                HttpResponse.BodyHandlers.ofInputStream());
        try (var in = resp.body()) {
            return WireResponse.read(resp.statusCode(), resp.headers().map(), in, r.maxResponseBytes());
        }
    }
    private WireResponse web(WireRequest r) {
        var b = web.method(r.method()).uri(r.uri()).headers(h -> r.headers().forEach((k,vs) -> vs.forEach(v -> h.add(k,v))));
        if (r.body().length > 0) b.bodyValue(r.body());
        return b.exchangeToMono(resp -> {
            var headers = SpringStatus.headers(resp.headers().asHttpHeaders());
            int status = SpringStatus.reactive(resp);
            return resp.bodyToMono(byte[].class).defaultIfEmpty(new byte[0])
                    .map(bytes -> new WireResponse(status, headers,
                            bytes.length > r.maxResponseBytes() ? new byte[0] : bytes,
                            bytes.length > r.maxResponseBytes()))
                    .onErrorResume(DataBufferLimitException.class, e -> reactor.core.publisher.Mono.just(
                            new WireResponse(status, headers, new byte[0], true)));
        }).block(r.timeout());
    }
    private WireResponse apache(WireRequest r) throws Exception {
        var req = new HttpUriRequestBase(r.method().name(), r.uri());
        r.headers().forEach((k,vs) -> vs.forEach(v -> req.addHeader(k,v)));
        if (r.body().length > 0) req.setEntity(new ByteArrayEntity(r.body(), null));
        // The raw-response overload is common to older and current HttpClient 5 releases. Bound the consumed bytes.
        try (var resp = apache.execute(req)) {
            Map<String,List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (var h : resp.getHeaders())
                headers.computeIfAbsent(h.getName(), k -> new ArrayList<>()).add(h.getValue());
            return WireResponse.read(resp.getCode(), headers, resp.getEntity() == null ? null :
                    resp.getEntity().getContent(), r.maxResponseBytes());
        }
    }
    public void close() throws java.io.IOException { apache.close(); }
}
