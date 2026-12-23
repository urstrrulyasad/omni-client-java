package io.github.urstrrulyasad.omniclient;

import io.github.urstrrulyasad.omniclient.autoconfigure.OmniAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

class AutoConfigurationTest {
    ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OmniAutoConfiguration.class));
    @Test void starterCreatesOneBean() {
        runner.withPropertyValues("omni.client.max-concurrency=2").run(c ->
                assertThat(c).hasSingleBean(OmniClient.class).hasSingleBean(OmniProperties.class));
    }
    @Test void disabled() {
        runner.withPropertyValues("omni.client.enabled=false").run(c ->
                assertThat(c).doesNotHaveBean(OmniClient.class));
    }
    @Test void invalidConfigurationFailsStartup() {
        runner.withPropertyValues("omni.client.max-concurrency=0").run(c -> assertThat(c).hasFailed());
    }
    @Test void backsOffUserBean() {
        runner.withBean(OmniClient.class,() -> new OmniClient(new OmniProperties())).run(c ->
                assertThat(c).hasSingleBean(OmniClient.class));
    }
}
