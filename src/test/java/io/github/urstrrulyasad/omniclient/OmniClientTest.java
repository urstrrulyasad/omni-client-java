package io.github.urstrrulyasad.omniclient;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.google.protobuf.StringValue;
import com.sun.net.httpserver.HttpServer;
import io.github.urstrrulyasad.omniclient.grpc.GrpcBinding;
import io.grpc.*;
import io.grpc.MethodDescriptor;
import io.grpc.inprocess.*;
import io.grpc.protobuf.ProtoUtils;
import io.grpc.stub.ServerCalls;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpMethod;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.*;
import io.github.urstrrulyasad.omniclient.transport.*;
import static org.junit.jupiter.api.Assertions.*;

class OmniClientTest {
    HttpServer server;
    OmniClient client;
    OmniProperties properties;
    String base;
    AtomicInteger httpCalls = new AtomicInteger();
    AtomicInteger grpcCalls = new AtomicInteger();
    @BeforeEach void setup() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/", exchange -> {
            httpCalls.incrementAndGet();
            byte[] request = exchange.getRequestBody().readAllBytes();
            String path = exchange.getRequestURI().getPath();
            int status = path.startsWith("/status/") ? Integer.parseInt(path.substring(8)) : 200;
            byte[] out = path.equals("/large") ? new byte[513] : path.equals("/broken") ?
                    "not-json".getBytes(StandardCharsets.UTF_8) : request.length == 0 ?
                    "response".getBytes(StandardCharsets.UTF_8) : request;
            exchange.getResponseHeaders().add("X-Result","present");
            if (status == 302) exchange.getResponseHeaders().add("Location",base + "/followed");
            if (status == 204 || exchange.getRequestMethod().equals("HEAD")) {
                exchange.sendResponseHeaders(status,-1);
            } else {
                exchange.sendResponseHeaders(status,out.length);
                exchange.getResponseBody().write(out);
            }
            exchange.close();
        });
        server.start();
        properties = new OmniProperties();
        properties.setAllowHttp(true);
        properties.setAllowedOrigins(List.of(base));
        properties.setApacheThresholdBytes(16);
        properties.setWebThresholdBytes(32);
        properties.setGrpcThresholdBytes(64);
        properties.setMaxRequestBytes(512);
        properties.setMaxResponseBytes(512);
        client = new OmniClient(properties);
    }
    @AfterEach void cleanup() throws Exception { client.close(); server.stop(0); }
    private <R> Operation<String,R> op(String path, Class<R> type) {
        return Operation.http("test",HttpMethod.POST,URI.create(base+path),type);
    }
    @ParameterizedTest
    @EnumSource(value=Transport.class,names={"REST_CLIENT","REST_TEMPLATE","APACHE","WEB_CLIENT","JDK"})
    void eachHttpTransportPreservesStatusAndDoesNotReplay(Transport transport) {
        if (!client.availableHttpTransports().contains(transport.name())) {
            assertEquals(Transport.REST_CLIENT,transport);
            assertEquals(Failure.UNSUPPORTED,client.send(op("/",String.class),"hello",Map.of(),transport,0).failure());
            assertEquals(0,httpCalls.get());
            return;
        }
        for (int status : new int[]{200,201,202,204,302,400,401,403,404,409,413,422,429,499,500,503,599}) {
            int before = httpCalls.get();
            var r = client.send(op("/status/"+status,String.class),"hello",Map.of(),transport,0);
            assertEquals(status,r.httpStatus(),transport+" "+status+" "+r.failure());
            assertNull(r.grpcCode());
            assertEquals(status < 300 ? Failure.NONE : Failure.HTTP_STATUS,r.failure());
            assertEquals(before+1,httpCalls.get());
            assertEquals(List.of("present"),r.headers().get("x-result"));
            if (status != 204) assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8),r.rawBody(),transport+" "+status);
            if (status >= 300 || status == 204) assertNull(r.body()); else assertEquals("hello",r.body());
        }
    }
    @ParameterizedTest
    @EnumSource(value=Transport.class,names={"REST_CLIENT","REST_TEMPLATE","APACHE","WEB_CLIENT","JDK"})
    void boundsAndDecode(Transport transport) {
        if (!client.availableHttpTransports().contains(transport.name())) {
            assertEquals(Transport.REST_CLIENT,transport);
            assertEquals(Failure.UNSUPPORTED,client.send(op("/",String.class),"hello",Map.of(),transport,0).failure());
            return;
        }
        var large = client.send(op("/large",String.class),null,Map.of(),transport,0);
        assertEquals(200,large.httpStatus(),transport+" "+large.failure());
        assertEquals(Failure.TOO_LARGE,large.failure());
        assertEquals(0,large.rawBody().length);
        var invalid = client.send(op("/broken",Dto.class),null,Map.of(),transport,0);
        assertEquals(200,invalid.httpStatus());
        assertEquals(Failure.DECODE,invalid.failure());
        assertArrayEquals("not-json".getBytes(StandardCharsets.UTF_8),invalid.rawBody());
        int before = httpCalls.get();
        assertEquals(Failure.TOO_LARGE,client.send(op("/",String.class),"x".repeat(513),
                Map.of(),transport,0).failure());
        assertEquals(before,httpCalls.get());
    }
    public record Dto(@JsonProperty("name") String name) {}
    private static String smallRoute(OmniClient c) {
        return c.availableHttpTransports().contains("REST_CLIENT") ? "REST_CLIENT" : "JDK";
    }
    @Test void legacyTemplateSupportsPatchWithoutRedirects() {
        var op = Operation.<String,String>http("patch",HttpMethod.PATCH,URI.create(base),String.class);
        assertTrue(client.send(op,"hi",Map.of(),Transport.REST_TEMPLATE,0).successful());
        assertEquals(1,httpCalls.get());
        assertTrue(client.send(op,"hi",Map.of(),Transport.JDK,0).successful());
    }
    @Test void routeByRealUtf8BytesExpectedResponseAndExplicitSelection() {
        var o = op("/",String.class);
        assertEquals(smallRoute(client),client.send(o,"a").transport());
        assertEquals("APACHE",client.send(o,"é".repeat(8)).transport());
        assertEquals("WEB_CLIENT",client.send(o,"a".repeat(32)).transport());
        assertEquals("WEB_CLIENT",client.send(o,"a",Map.of(),Transport.AUTO,100).transport());
        assertEquals("JDK",client.send(o,"a",Map.of(),Transport.JDK,100).transport());
        assertEquals(Failure.UNSUPPORTED,client.send(o,"a",Map.of(),Transport.GRPC,0).failure());
    }
    @Test void targetAndHeaderSecurity() {
        for (String uri : List.of("http://127.0.0.1:1/","http://evil.example/",
                "http://name@127.0.0.1:"+server.getAddress().getPort()+"/",
                base+"/#fragment","file:///etc/passwd","//127.0.0.1/x")) {
            var o = Operation.<String,String>http("bad",HttpMethod.GET,URI.create(uri),String.class);
            assertEquals(Failure.BLOCKED_TARGET,client.send(o,null).failure(),uri);
        }
        for (var headers : List.of(Map.of("Host",List.of("other")),Map.of("X-Bad",List.of("a\r\nb: c")),
                Map.of("Content-Length",List.of("2")),Map.of("X Bad",List.of("x")),
                Map.of("Transfer-Encoding",List.of("chunked")),Map.of("Proxy-Authorization",List.of("secret")))) {
            assertEquals(Failure.INVALID_REQUEST,client.send(op("/",String.class),"x",headers,Transport.AUTO,0).failure());
        }
        assertEquals(Failure.INVALID_REQUEST,client.send(Operation.http("get",HttpMethod.GET,URI.create(base),String.class),"x").failure());
        assertEquals(0,httpCalls.get());
    }
    @Test void typedJsonAndResponseDefensiveCopies() {
        var op = Operation.<Dto,Dto>http("dto",HttpMethod.POST,URI.create(base),Dto.class);
        var r = client.send(op,new Dto("hello"));
        assertEquals(new Dto("hello"),r.body());
        byte[] raw = r.rawBody(); raw[0] = 0;
        assertNotEquals(0,r.rawBody()[0]);
        assertEquals(Failure.TOO_LARGE,client.send(op,new Dto("a".repeat(600))).failure());
    }
    @Test void defaultsDenyAndCustomAdapterIsExplicit() throws Exception {
        try (var defaultClient = new OmniClient(new OmniProperties())) {
            assertEquals(Failure.BLOCKED_TARGET,defaultClient.send(op("/",String.class),"hello").failure());
        }
        AtomicInteger customCalls = new AtomicInteger();
        HttpTransport custom = new HttpTransport() {
            public String id() { return "PARTNER"; }
            public WireResponse exchange(WireRequest r) {
                customCalls.incrementAndGet();
                return new WireResponse(200,Map.of(),r.body(),false);
            }
        };
        try (var c = new OmniClient(properties,List.of(custom))) {
            assertEquals("hi",c.send(op("/",String.class),"hi",Map.of(),"partner",0).body());
            assertEquals(smallRoute(c),c.send(op("/",String.class),"hi").transport());
            assertEquals(1,customCalls.get());
            assertEquals(Failure.UNSUPPORTED,c.send(op("/",String.class),"hi",Map.of(),"nope",0).failure());
        }
    }
    @Test void boundedConcurrencyAndTimeoutDoNotReplay() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        properties.setMaxConcurrency(1);
        properties.setConnectTimeout(java.time.Duration.ofMillis(100));
        properties.setTimeout(java.time.Duration.ofMillis(300));
        HttpTransport slow = new HttpTransport() {
            public String id() { return "SLOW"; }
            public WireResponse exchange(WireRequest r) throws Exception {
                calls.incrementAndGet(); entered.countDown();
                release.await();
                return new WireResponse(200,Map.of(),new byte[0],false);
            }
        };
        try (var c = new OmniClient(properties,List.of(slow))) {
            var pending = CompletableFuture.supplyAsync(() -> c.send(op("/",String.class),"payload",Map.of(),"SLOW",0));
            assertTrue(entered.await(2,TimeUnit.SECONDS));
            assertEquals(Failure.OVERLOADED,c.send(op("/",String.class),"other",Map.of(),"SLOW",0).failure());
            assertEquals(Failure.TIMEOUT,pending.get(2,TimeUnit.SECONDS).failure());
            assertEquals(1,calls.get());
            assertEquals(0,httpCalls.get());
        } finally { release.countDown(); }
    }
    @Test void responseToStringDoesNotLeak() {
        var r = new OmniResponse<>("REST_CLIENT",200,null,200,"secret",
                "secret".getBytes(StandardCharsets.UTF_8),Map.of("authorization",List.of("Bearer secret")),Failure.NONE,6);
        assertFalse(r.toString().contains("secret"));
    }
    @Test void realGrpcRoundTripBothDirectionsAndNoImplicitFallback() throws Exception {
        var rpc = MethodDescriptor.<StringValue,StringValue>newBuilder()
                .setType(MethodDescriptor.MethodType.UNARY).setFullMethodName("test.Echo/Echo")
                .setRequestMarshaller(ProtoUtils.marshaller(StringValue.getDefaultInstance()))
                .setResponseMarshaller(ProtoUtils.marshaller(StringValue.getDefaultInstance())).build();
        var name = InProcessServerBuilder.generateName();
        AtomicReference<String> token = new AtomicReference<>();
        Server grpcServer = InProcessServerBuilder.forName(name).directExecutor()
                .intercept(new ServerInterceptor() {
                    public <ReqT,RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT,RespT> call,
                            Metadata headers, ServerCallHandler<ReqT,RespT> next) {
                        token.set(headers.get(Metadata.Key.of("authorization",Metadata.ASCII_STRING_MARSHALLER)));
                        return next.startCall(call,headers);
                    }
                })
                .addService(ServerServiceDefinition.builder("test.Echo").addMethod(rpc,
                    ServerCalls.asyncUnaryCall((input, observer) -> {
                        grpcCalls.incrementAndGet();
                        if (input.getValue().startsWith("reject")) {
                            observer.onError(Status.PERMISSION_DENIED.asRuntimeException()); return;
                        }
                        observer.onNext(input); observer.onCompleted();
                    })).build()).build().start();
        ManagedChannel channel = InProcessChannelBuilder.forName(name).directExecutor().disableRetry().build();
        try {
            var binding = GrpcBinding.<String,String,StringValue,StringValue>unary(channel,rpc,
                    StringValue::of,StringValue::getValue,Set.of("authorization"));
            var op = new Operation<>("echo",HttpMethod.POST,URI.create(base),String.class,binding);
            assertEquals(smallRoute(client),client.send(op,"small").transport());
            var large = client.send(op,"a".repeat(64));
            assertEquals("GRPC",large.transport()); assertNull(large.httpStatus());
            assertEquals(0,large.grpcCode()); assertEquals("a".repeat(64),large.body());
            assertEquals(smallRoute(client),client.send(op,"small").transport());
            assertEquals("GRPC",client.send(op,"small",Map.of(),Transport.AUTO,64).transport());
            assertEquals("APACHE",client.send(op,"a".repeat(64),Map.of(),Transport.APACHE,64).transport());
            assertEquals("GRPC",client.send(op,"small",Map.of("authorization",List.of("Bearer demo")),Transport.GRPC,0).transport());
            assertEquals("Bearer demo",token.get());
            assertEquals(Failure.INVALID_REQUEST,client.send(op,"small",Map.of("x-unmapped",List.of("x")),Transport.GRPC,0).failure());
            int before = httpCalls.get(), rpcBefore = grpcCalls.get();
            var rejected = client.send(op,"reject"+"a".repeat(64));
            assertEquals(Failure.GRPC_STATUS,rejected.failure()); assertNull(rejected.httpStatus());
            assertEquals(Status.Code.PERMISSION_DENIED.value(),rejected.grpcCode()); assertEquals(403,rejected.equivalentHttpStatus());
            assertEquals(before,httpCalls.get()); assertEquals(rpcBefore+1,grpcCalls.get());
            var grpcOnly = new Operation<>("grpc-only",null,null,String.class,binding);
            assertEquals("GRPC",client.send(grpcOnly,"small").transport());
            assertEquals(Failure.UNSUPPORTED,client.send(grpcOnly,"small",Map.of(),Transport.JDK,0).failure());
        } finally { channel.shutdownNow(); grpcServer.shutdownNow(); }
    }
}
