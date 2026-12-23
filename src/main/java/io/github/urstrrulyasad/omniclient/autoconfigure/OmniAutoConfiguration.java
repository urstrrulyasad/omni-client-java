package io.github.urstrrulyasad.omniclient.autoconfigure;

import io.github.urstrrulyasad.omniclient.*;
import io.github.urstrrulyasad.omniclient.transport.HttpTransport;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(OmniProperties.class)
@ConditionalOnProperty(prefix="omni.client",name="enabled",havingValue="true",matchIfMissing=true)
public class OmniAutoConfiguration {
    @Bean(destroyMethod="close")
    @ConditionalOnMissingBean(OmniClient.class)
    public OmniClient omniClient(OmniProperties properties, ObjectProvider<HttpTransport> adapters) {
        return new OmniClient(properties, adapters.orderedStream().toList());
    }
}
