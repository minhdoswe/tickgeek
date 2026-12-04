package minhdoswe.tickgeek.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import jakarta.servlet.DispatcherType;

@Configuration
public class SecurityConfig {

    /** Anonymous POSTs. The registration and refresh endpoints check the token in their body. */
    static final String[] PUBLIC_ENDPOINTS = {
        "/api/auth/code-requests",
        "/api/auth/code-verifications",
        "/api/auth/registration-lookups",
        "/api/auth/registrations",
        "/api/auth/token-refreshes",
        "/api/auth/sign-outs",
    };

    static final String[] PUBLIC_GET_ENDPOINTS = {
        "/api/health",
    };

    /** GETs that need a valid access token (specs/004-complete-registration/research.md R6). */
    static final String[] AUTHENTICATED_GET_ENDPOINTS = {
        "/api/users/me",
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(server -> server.jwt(Customizer.withDefaults()))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, AUTHENTICATED_GET_ENDPOINTS).authenticated()
                        .anyRequest().denyAll());
        return http.build();
    }
}
