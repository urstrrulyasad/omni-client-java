package example;

import com.sun.net.httpserver.HttpServer;
import io.github.urstrrulyasad.omniclient.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.http.HttpMethod;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ConsumerSmokeTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class App {}

    @Test void discoversStarterFromSingleArtifactAndSupportsEveryHttpAdapter() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/", e -> {
            var bytes = "hello".getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200,bytes.length);
            e.getResponseBody().write(bytes);
            e.close();
        });
        server.start();
        String base = "http://127.0.0.1:"+server.getAddress().getPort();
        try (var context = new SpringApplicationBuilder(App.class).web(WebApplicationType.NONE)
                .properties("omni.client.allow-http=true","omni.client.allowed-origins[0]="+base,
                        "spring.main.banner-mode=off").run()) {
            var client = context.getBean(OmniClient.class);
            var op = Operation.<Void,String>http("hello",HttpMethod.GET,URI.create(base),String.class);
            boolean modern = org.springframework.util.ClassUtils.isPresent("org.springframework.web.client.RestClient",getClass().getClassLoader());
            assertEquals(modern,client.availableHttpTransports().contains("REST_CLIENT"));
            assertTrue(client.availableHttpTransports().containsAll(java.util.Set.of("REST_TEMPLATE","APACHE","WEB_CLIENT","JDK")));
            for (String transport : client.availableHttpTransports()) {
                var response = client.send(op,null,Map.of(),transport,0);
                assertEquals(200,response.httpStatus(),response.toString());
                assertEquals("hello",response.body());
            }
            assertEquals(modern ? "REST_CLIENT" : "JDK",client.send(op,null).transport());
            if (!modern) assertEquals(Failure.UNSUPPORTED,client.send(op,null,Map.of(),Transport.REST_CLIENT,0).failure());
        } finally { server.stop(0); }
    }
}
