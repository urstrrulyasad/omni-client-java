# Configuration and responses

All properties are under `omni.client`. Configuration is bound at startup. A custom `OmniClient` bean replaces the automatically created one. Set `enabled=false` to disable auto-configuration.

| Property | Default | Meaning |
|---|---|---|
| enabled | true | Auto-configure the facade |
| allow-http | false | Explicitly permit cleartext HTTP origins (local development only by default) |
| allowed-origins | [] | Exact scheme, host, effective port; no paths/query/credentials; default deny |
| apache-threshold-bytes | 16384 | AUTO Apache threshold, inclusive |
| web-threshold-bytes | 131072 | AUTO WebClient threshold, inclusive |
| grpc-threshold-bytes | 262144 | AUTO gRPC threshold, inclusive for dual operations |
| max-request-bytes | 4194304 | HTTP serialized bytes / gRPC protobuf bytes |
| max-response-bytes | 8388608 | HTTP raw bytes / gRPC protobuf bytes |
| connect-timeout | 3s | HTTP connect timeout |
| timeout | 15s | Overall wait budget for transport dispatch and decoding; gRPC deadline |
| max-concurrency | 32 | Maximum in-flight dispatch workers, no queue, 1–1024 |

Thresholds must be positive and ascending; limits must be positive; timeouts must be at least 1 ms and connect timeout cannot exceed total timeout. Changes require bean recreation. Configure allowed origins at deployment, not from end-user input.

## Legacy Spring compatibility

On Spring Framework 5.3 and 6.0, no RestClient API exists. AUTO selects JDK for small HTTP requests, and an explicit REST_CLIENT request fails locally with UNSUPPORTED. Use REST_TEMPLATE explicitly for applications migrating from the classic API. Its JDK-backed adapter supports PATCH, numeric status codes and bounded raw error bodies without redirects. Spring 5 WebClient is backed by Reactor Netty; Spring 6+ uses the explicit JDK connector when present. The facade and policy checks remain unchanged. Inspect `client.availableHttpTransports()` for built-in and custom HTTP IDs available in your current application.

Older Spring Boot releases are supported only as a migration/functional compatibility target, not a recommended security baseline. They still require Java 17+ for Omni Client, and the JVM version must be supported by the chosen Spring Boot version.

## Request and response formats

Payloads: null/no body, byte arrays (octet stream), Strings (UTF-8), or DTO objects (JSON with the starter's own Jackson 2 mapper and Java time module). The default content type can be overridden using trusted headers. GET/HEAD bodies are rejected locally. Header names are case-insensitive, values support multiple values, control characters and transport/framing headers are rejected. Use trusted static/configured URIs (encoded URI values, not string-concatenated user input). No transparent request compression or automatic content decompression policy is provided; use uncompressed server responses.

The DTO decoder uses a Java class, not a generic type token. For lists or other parameterized responses, use byte[] and decode with your own mapper; the next release can add type tokens. Response Strings are interpreted as UTF-8. Empty 2xx replies succeed with a null typed body. Raw bodies are defensively copied and bounded. HTTP non-2xx replies have null typed body but bounded raw bytes for application-specific error decoding.

| Failure | Meaning |
|---|---|
| NONE | Successful HTTP 2xx / gRPC OK with successful decode |
| HTTP_STATUS | Actual non-2xx reply, including redirects (not followed) |
| GRPC_STATUS | Native unsuccessful RPC status |
| INVALID_REQUEST | Invalid payload, header, expected size or RPC metadata mapping |
| BLOCKED_TARGET | HTTP origin is not permitted |
| TOO_LARGE | Serialized request or received body exceeds size policy |
| DECODE | Successful status received but typed response could not be decoded |
| TIMEOUT | Deadline or transport wait elapsed |
| IO | Connection, TLS or unexpected transport failure |
| UNSUPPORTED | Requested adapter or endpoint not configured |
| OVERLOADED | No dispatch worker available / client already closed |

`httpStatus` is null for gRPC/local errors, `grpcCode` is null for HTTP/local errors, `equivalentHttpStatus` is absent for local errors. When known, HTTP status is preserved on oversized or malformed body responses. A transport interruption before a response can be collected may lose status. gRPC inbound enforcement can return native RESOURCE_EXHAUSTED instead of a locally classified TOO_LARGE. Do not treat an HTTP-equivalent mapping as a real upstream status. For a timeout, the remote operation might still have been applied; query business state before any retry.

## Concurrency and lifecycle

This facade is **blocking**, including the WebClient adapter. Do not call it on a Reactor event-loop thread. Dispatch occurs on a bounded worker pool; saturation returns OVERLOADED. Timeout triggers best-effort cancellation, not guaranteed remote cancellation. Payload serialization occurs before dispatch and may consume caller time. Use trusted DTOs and mappers.

The Spring bean closes its worker pool and Apache client on container shutdown. gRPC channels and custom adapter resources are owned by their application and must be closed by it. The JDK HTTP client is shared across the three JDK-backed adapters and follows JVM lifecycle/GC on Java 17. The internal clients do not automatically inherit application-specific authentication, proxy, observability or customized Spring Boot builders.
