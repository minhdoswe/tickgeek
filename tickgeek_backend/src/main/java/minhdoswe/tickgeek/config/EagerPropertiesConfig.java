package minhdoswe.tickgeek.config;

import org.springframework.boot.LazyInitializationExcludeFilter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates every {@code @ConfigurationProperties} record at startup, despite lazy initialization,
 * so a missing or too-short secret stops the app before it serves any request.
 */
@Configuration
public class EagerPropertiesConfig {

    @Bean
    public static LazyInitializationExcludeFilter configurationPropertiesExcludeFilter() {
        return (beanName, definition, beanType) -> beanType.isAnnotationPresent(ConfigurationProperties.class);
    }
}
