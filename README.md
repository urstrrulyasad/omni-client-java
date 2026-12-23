# Omni Client Spring Boot Starter

One dependency. One outbound request API. Choose HTTP or explicitly bound unary gRPC without changing application-level response handling.

Omni Client is an open-source, early-stage Java library for Spring Boot services. It does not generate a gRPC API from an arbitrary REST URL. If both endpoints implement the same business operation, bind them once and let the client choose before sending a request. There is no automatic replay or protocol fallback.

**Java/Maven project:** `main` contains the Java starter, integration tests, documentation and the optional Python dependency-audit utility. There is no TypeScript or JavaScript frontend on `main`.

## Features

- Spring Boot 2.5–2.7, 3.0–3.5 and 4.0–4.2 compatibility (tested patch versions); Java 17+ source and target. One JAR works across Spring Framework 5, 6 and 7.
- Built-in Spring RestClient (where available), RestTemplate, Apache HttpClient 5, Spring WebClient and JDK HttpClient adapters; custom adapters via the `HttpTransport` SPI.
- Automatic size-based routing and explicit client overrides per call.
- Optional unary gRPC bindings with protobuf mappings, deadlines and native status codes.
- A single response envelope: actual HTTP status or gRPC status, optional equivalent HTTP code, typed success body, bounded raw bytes, multivalued response headers, and failure category.
- Secure defaults: HTTP origin allowlist, HTTPS only unless explicitly enabled, no redirects, no library-level automatic retry, request/response limits, bounded concurrency, and redacted response string representation.

## Install the free preview

Version `0.1.0-preview.2` is a versioned preview distributed from this project's public `maven-releases` branch (not Maven Central). Both original preview releases were migrated byte-for-byte; their Maven coordinates are unchanged. Users of the earlier repository must use the new repository URL below. Configure the repository once in your application's Maven POM or artifact manager:

```xml
<repositories>
  <repository>
    <id>omni-preview</id>
    <url>https://raw.githubusercontent.com/urstrrulyasad/omni-client-java/maven-releases/</url>
    <releases><enabled>true</enabled><checksumPolicy>fail</checksumPolicy></releases>
    <snapshots><enabled>false</enabled></snapshots>
  </repository>
</repositories>
```

Then add exactly one Omni dependency:

```xml
<dependency>
  <groupId>io.github.urstrrulyasad</groupId>
  <artifactId>omni-client-spring-boot-starter</artifactId>
  <version>0.1.0-preview.2</version>
</dependency>
```

Gradle:

```kotlin
repositories {
    mavenCentral()
    maven {
        url = uri("https://raw.githubusercontent.com/urstrrulyasad/omni-client-java/maven-releases/")
        content { includeGroup("io.github.urstrrulyasad") }
    }
}
dependencies {
    implementation("io.github.urstrrulyasad:omni-client-spring-boot-starter:0.1.0-preview.2")
}
```

Alternatively, build from source using `mvn clean install`, then use the same coordinates from the local Maven repository. If your organization prohibits direct GitHub-hosted artifacts, mirror the verified preview to an approved repository after review.

**Recommended:** Spring Boot 4.2.1, the current stable version at the date of release, or a supported security-patched version. Older 2.x, 3.x and 4.0 dependency sets passed functional tests but had OSV findings; see [the security assessment](SECURITY.md) before use.

The starter requires **Java 17 or newer** even in older Boot projects. Java 8/11 and Boot before 2.5 are not covered. Honor the JVM range supported by your chosen Boot release.

Use your application's Spring Boot parent/BOM. Do not add a second Boot BOM. Align gRPC and protobuf dependency versions in your application if your BOM overrides them. No separate Omni module is required.

## Quick start

Configure trusted downstream origins in `application.yml`. With no allowed origins, all HTTP destinations are blocked.

```yaml
omni:
  client:
    allowed-origins:
      - https://api.example.com
    timeout: 15s
    connect-timeout: 3s
    max-request-bytes: 4194304
    max-response-bytes: 8388608
```

Inject `OmniClient` and configure an operation:

```java
import io.github.urstrrulyasad.omniclient.*;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.util.List;
import java.util.Map;

@Service
class CustomerService {
    private final OmniClient client;

    CustomerService(OmniClient client) { this.client = client; }

    record CustomerRequest(String customerId) {}
    record Customer(String customerId, String name) {}

    private final Operation<CustomerRequest, Customer> lookup =
        Operation.http("customer-lookup", HttpMethod.POST,
            URI.create("https://api.example.com/customers/lookup"), Customer.class);

    OmniResponse<Customer> lookup(String id) {
        return client.send(lookup, new CustomerRequest(id));
    }

    OmniResponse<Customer> lookupWithApache(String id, String token) {
        return client.send(lookup, new CustomerRequest(id),
            Map.of("authorization", List.of("Bearer " + token)),
            Transport.APACHE, 0);
    }
}
```

In your service or controller, inspect `response.successful()` and `response.failure()`; do not assume a body exists. For HTTP, `httpStatus()` is the real received numeric status (including unusual nonstandard numeric codes accepted by the transport). For gRPC, `grpcCode()` is the native gRPC numeric status. `equivalentHttpStatus()` is only a mapping for gRPC; no HTTP response was received. Local failures may have neither code. Errors retain raw response bytes only within configured limits. Avoid logging raw data or credentials.

## Automatic selection

| Selection | Default behavior |
|---|---|
| REST_CLIENT | Metric below 16 KiB when available (Spring Framework 6.1+) |
| JDK | Metric below 16 KiB when RestClient is absent; also explicit override |
| APACHE | Metric at least 16 KiB and below 128 KiB |
| WEB_CLIENT | Metric at least 128 KiB if gRPC is not eligible |
| GRPC | Metric at least 256 KiB **and** operation has an RPC binding; also selected for gRPC-only operations |
| REST_TEMPLATE | Explicit legacy-compatible override |
| Custom ID | Explicit override using an application-owned adapter |

Metric = max(actual serialized HTTP request length, caller's expected response bytes). Zero expected response bytes means unknown. For a gRPC-only or explicitly gRPC call, the protobuf request itself is measured and limited by the binding.

Every call independently makes a routing decision. A large call can use gRPC and a subsequent small call can use HTTP. An explicit override wins over thresholds; unsupported routes fail locally. On Boot 2.5–2.7 and 3.0–3.1, explicit REST_CLIENT is unsupported (it did not exist in those Spring releases); AUTO deterministically uses JDK for small HTTP requests. REST_TEMPLATE provides a genuine RestTemplate adapter using the same JDK transport, including PATCH and raw non-2xx status/body handling. The WebClient adapter uses Reactor Netty on Spring 5 and the official JDK connector where available. Use `client.availableHttpTransports()` to inspect the actual classpath's adapter IDs. If gRPC is unbound, large requests stay on eligible HTTP transports. A REST-only server cannot suddenly receive gRPC, and a gRPC-only server cannot receive ordinary REST. The defaults are policy examples, not benchmark-proven cutoffs.

```java
var result = client.send(lookup, new CustomerRequest("123"),
    Map.of(), Transport.AUTO, 512 * 1024L); // estimated response size
```

See [gRPC setup](docs/GRPC.md) for a full dual-protocol binding and [configuration](docs/CONFIGURATION.md) for all options.

## Repository layout

```text
src/main/java/       Java starter, unified facade, transport SPI, gRPC, auto-config
src/main/resources/ Boot auto-configuration discovery
src/test/java/       HTTP/gRPC integration, policy and configuration tests
docs/               Usage, architecture, security, review and compatibility
examples/           Consumer examples
tools/audit-runtime.py  Optional OSV runtime-dependency audit tool
.github/workflows/  Compatibility CI
```

## Documentation

- [Changelog](CHANGELOG.md)
- [Compatibility and security matrix](docs/COMPATIBILITY.md)
- [Configuration and response handling](docs/CONFIGURATION.md)
- [Explicit gRPC contract, automatic switching](docs/GRPC.md)
- [Implement any custom HTTP adapter](docs/EXTENSIONS.md)
- [Design, enhancements and limitations](docs/ARCHITECTURE.md)
- [Security model and test evidence](SECURITY.md)
- [Contributing](CONTRIBUTING.md)

Run the suite: `mvn clean verify`.

License: [Apache License 2.0](LICENSE).
