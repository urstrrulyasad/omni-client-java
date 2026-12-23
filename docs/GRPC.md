# Dual HTTP/gRPC operations

gRPC requires an actual deployed service and method schema. The REST endpoint and the RPC must have equivalent semantics, auth, validation, and response mapping. The starter cannot derive a server's RPC contract from a URL or from payload class alone.

A unary protobuf contract example (compile with your normal protobuf/gRPC code generation):

```proto
syntax = "proto3";
package example;
option java_multiple_files = true;
option java_package = "example";
service CustomerDirectory {
  rpc Lookup(CustomerQuery) returns (CustomerReply);
}
message CustomerQuery { string customer_id = 1; }
message CustomerReply { string customer_id = 1; string name = 2; }
```

In your application configure a managed channel (TLS; trusted fixed service):

```java
@Bean(destroyMethod = "shutdownNow")
ManagedChannel customerChannel() {
    return ManagedChannelBuilder.forAddress("grpc.example.com", 443)
            .useTransportSecurity()
            .disableRetry()
            .build();
}
```

Use the generated method descriptor and typed conversion functions. The following uses the CustomerRequest and Customer records from the README.

```java
import io.github.urstrrulyasad.omniclient.*;
import io.github.urstrrulyasad.omniclient.grpc.GrpcBinding;
import io.grpc.ManagedChannel;
import org.springframework.http.HttpMethod;
import java.net.URI;
import java.util.Set;

GrpcBinding<CustomerRequest, Customer> rpc = GrpcBinding.unary(
    customerChannel,
    example.CustomerDirectoryGrpc.getLookupMethod(),
    dto -> example.CustomerQuery.newBuilder()
        .setCustomerId(dto.customerId()).build(),
    proto -> new Customer(proto.getCustomerId(), proto.getName()),
    Set.of("authorization", "x-request-id"));

Operation<CustomerRequest, Customer> lookup = new Operation<>(
    "customer-lookup", HttpMethod.POST,
    URI.create("https://api.example.com/customers/lookup"),
    Customer.class, rpc);
```

With both endpoints defined, choose AUTO or explicitly choose a transport:

```java
var small = client.send(lookup, new CustomerRequest("123"));
var large = client.send(lookup, new CustomerRequest("123"),
    Map.of(), Transport.AUTO, 512 * 1024L);
var forceGrpc = client.send(lookup, new CustomerRequest("123"),
    Map.of(), Transport.GRPC, 0);
var forceHttp = client.send(lookup, new CustomerRequest("123"),
    Map.of(), Transport.JDK, 0);
```

An operation can be gRPC-only by setting URI and HTTP method to null. Explicit HTTP then fails locally. The channel is application-owned, not selected via HTTP origin configuration. Production code must restrict targets and ensure TLS and server identity verification, authenticated metadata or call credentials, appropriate inbound metadata limits, controlled retry policy and safe network egress.

Caller-supplied headers must be explicitly allowed as ASCII metadata keys for this RPC. An unknown header fails locally; it is never silently discarded. Binary metadata is not supported in this preview. The envelope merges ASCII response headers/trailers; values may be sensitive. Native gRPC codes are preserved alongside an informational HTTP equivalent.

## Why no post-send fallback?

When a remote service receives an HTTP POST, an error or timeout does not prove that it did not change state. Resending as gRPC can double-submit a transfer. AUTO chooses once using known outbound bytes or the caller's expected incoming size; no automatic second network call is made by this library. If an unpredictable response exceeds the cap, return a failure and let the business workflow decide safely. Do not enable channel/transport retry for non-idempotent operations without server-side idempotency.
