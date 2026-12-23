package io.github.urstrrulyasad.omniclient.transport;

import io.github.urstrrulyasad.omniclient.OmniProperties;
import java.net.http.HttpClient;
import org.springframework.http.client.reactive.ClientHttpConnector;

final class WebConnectors {
    private WebConnectors() {}
    static ClientHttpConnector create(OmniProperties p, HttpClient jdk) {
        return SpringStatus.present("org.springframework.http.client.reactive.JdkClientHttpConnector")
                ? Modern.create(jdk) : Legacy.create(p);
    }
    private static final class Modern {
        static ClientHttpConnector create(HttpClient jdk) {
            return new org.springframework.http.client.reactive.JdkClientHttpConnector(jdk);
        }
    }
    private static final class Legacy {
        static ClientHttpConnector create(OmniProperties p) {
            var http = reactor.netty.http.client.HttpClient.create()
                    .followRedirect(false).disableRetry(true)
                    .option(io.netty.channel.ChannelOption.CONNECT_TIMEOUT_MILLIS,
                            (int)Math.min(Integer.MAX_VALUE,p.getConnectTimeout().toMillis()))
                    .responseTimeout(p.getTimeout());
            return new org.springframework.http.client.reactive.ReactorClientHttpConnector(http);
        }
    }
}
