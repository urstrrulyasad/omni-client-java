# Custom HTTP clients

The built-in IDs are REST_CLIENT, REST_TEMPLATE, APACHE, WEB_CLIENT, JDK. All built-in IDs, AUTO and GRPC are reserved even when unavailable on the classpath. Use client.availableHttpTransports() to discover active HTTP IDs. To use another Java HTTP client (OkHttp, Feign, a vendor SDK, etc.), implement the `HttpTransport` interface and register it as a Spring bean. The application supplies that client's dependency; the Omni starter does not bundle every possible HTTP library.

```java
@Bean
HttpTransport partnerAdapter(PartnerHttpClient partner) {
    return new HttpTransport() {
        @Override public String id() { return "PARTNER"; }

        @Override public WireResponse exchange(WireRequest request) throws Exception {
            // Illustrative API: implement with the actual client of your choice.
            // Return numerical status and all headers for any HTTP response.
            // Enforce request.timeout() and request.maxResponseBytes().
            // Disable redirects, retries and uncontrolled decompression.
            // Close streams on every path.
            return partner.exchangeBounded(request);
        }
    };
}
```

The above uses a hypothetical PartnerHttpClient, not a bundled class. A custom adapter is invoked with validated URI, method, headers and serialized bytes. Select it with the overload taking a string:

```java
var result = client.send(operation, payload, Map.of(), "PARTNER", 0);
```

IDs are case-insensitive; duplicate/reserved IDs fail startup. Custom clients are never automatically selected by thresholds in this preview. A custom transport is trusted code and can bypass network protections; it is responsible for equivalent timeout, redirect, TLS, size, resource and retry controls. The facade checks the returned size as a second layer, but it cannot prevent an adapter from buffering too much before it returns. Manage custom client resources using Spring bean lifecycle.
