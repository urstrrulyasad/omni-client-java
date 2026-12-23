# Architecture and code review

## Design objective

Omni Client is a native, installable Java/Maven starter. A single application-facing API supports operation-specific transport selection, bounded responses, and explicit HTTP/gRPC contracts. No frontend or code generation is required.

## Architecture

```mermaid
flowchart TD
    A[Application service] --> B[OmniClient]
    B --> C[Validate headers and serialized payload]
    C --> D{Explicit transport or AUTO?}
    D --> E[Operation-specific routing policy]
    E --> F[REST_CLIENT / REST_TEMPLATE / APACHE / WEB_CLIENT / JDK / custom]
    E --> G[Bound unary gRPC]
    F --> H[Validate exact HTTP origin]
    H --> I[HTTP server]
    G --> J[Configured gRPC server]
    I --> K[Bounded unified response]
    J --> K
    K --> A
```

No mutable per-operation route cache: transport decisions are independent per call. No cross-protocol replay. The service binding is per operation, not per DTO class. Raw transport and business-level status are distinct. The HTTP response body is decoded only for successful statuses and retains raw data within the byte limit.

## Design choices

- One ordinary starter JAR; no executable Spring Boot application, bundled server, generation requirement or classpath bytecode changes.
- RestClient uses an explicit JDK factory when available. RestTemplate uses a JDK-backed portable factory (including a version-specific status bridge). WebClient uses the explicit JDK connector on modern Spring, or a no-redirect/no-retry Reactor Netty connector on Spring 5. Apache is separately pooled. Therefore the labels represent client APIs, not five distinct network engines. The Reactors/Netty dependency is carried for the Spring 5 compatibility path; the application BOM manages its versions.
- The starter uses its own Jackson 2 codec, including on Spring Boot 4, to provide consistent JSON byte measurement. It does not mutate the application's mapper or enable polymorphic default typing.
- No hidden retry, failover, certificate-verification bypass or arbitrary URL-to-RPC conversion.
- Secure default origin allowlist and bounded worker count prioritize safety over convenience.

## Cross-generation behavior

The single JAR is compiled on modern Spring. Both legacy `META-INF/spring.factories` and current `AutoConfiguration.imports` register the same conditional bean. Spring versions are not guessed from a string: adapter availability is based on actual class presence, and Spring's changed native status accessor is bridged at runtime. This avoids eager linkage to RestClient on Spring 5 or 6.0. AUTO uses JDK for small HTTP requests on those versions. No compatibility pathway disables TLS validation, follows redirects, silently substitutes an explicitly requested unavailable client, or sends an extra request.

## Enhancements after the preview

1. Benchmark payload distributions and network latency, then replace fixed example thresholds with calibrated per-operation policy; introduce pluggable routing and capability discovery with explicit trust.
2. Add truly asynchronous reactive API and streaming gRPC/HTTP support for very large bodies (current version buffers, with limits).
3. Add generic response type tokens, configurable codecs, media-type/charset handling and content negotiation.
4. Add opt-in Micrometer observations/traces with low-cardinality labels and no sensitive content.
5. Add bounded retries, backoff, circuit breakers/bulkheads only with idempotency contracts; avoid hedged payment requests.
6. Provide first-party OkHttp and Feign adapters if demand exists; RestTemplate is deprecated in Spring Framework 7, so prefer RestClient on modern applications; the explicit REST_TEMPLATE adapter is maintained for legacy compatibility.
7. Add per-operation authentication/SSL-bundle integration, mTLS integration tests, DNS/egress enforcement and load tests; don't use the current allowlist as sole SSRF defense.
8. Publish signed releases to Maven Central, produce SBOMs, automate vulnerability triage and verify consumption from actual artifact releases.

No throughput/latency superiority, universal client compatibility, or production/security certification is asserted.
