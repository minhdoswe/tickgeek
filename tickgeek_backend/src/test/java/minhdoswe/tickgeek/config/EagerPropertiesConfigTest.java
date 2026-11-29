package minhdoswe.tickgeek.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.LazyInitializationBeanFactoryPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class EagerPropertiesConfigTest {

    /** Lazy initialization as `spring.main.lazy-initialization: true` sets it up. */
    private final ApplicationContextRunner lazyContext = new ApplicationContextRunner()
            .withInitializer(context -> context.addBeanFactoryPostProcessor(new LazyInitializationBeanFactoryPostProcessor()))
            .withUserConfiguration(TokenPropertiesConfig.class);

    /**
     * Proves a missing JWT secret stops startup even with lazy initialization on.
     * <p>
     * Cases: no secret with the filter → startup fails; no secret without it → starts, so the
     * first case fails only because of the filter.
     */
    @Test
    void missingSecretStopsStartup() {
        // When / Then: with the filter, the context refuses to start
        lazyContext.withUserConfiguration(EagerPropertiesConfig.class)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("tickgeek.auth.tokens.jwt-secret"));
        // When / Then: without it, the record is never created and the context starts
        lazyContext.run(context -> assertThat(context).hasNotFailed());
    }

    @Configuration
    @EnableConfigurationProperties(TokenProperties.class)
    static class TokenPropertiesConfig {
    }
}
