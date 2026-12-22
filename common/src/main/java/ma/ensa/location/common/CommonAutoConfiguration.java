package ma.ensa.location.common;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import ma.ensa.location.common.error.ApiExceptionHandler;
import ma.ensa.location.common.security.RoleConverter;
import ma.ensa.location.common.security.SecurityProblemHandlers;

/**
 * Appliquée automatiquement à tout module qui dépend de "common".
 * Un module peut déclarer sa propre SecurityFilterChain pour remplacer celle-ci.
 */
@AutoConfiguration(before = ServletWebSecurityAutoConfiguration.class,
        beforeName = "org.springframework.boot.security.oauth2.server.resource.autoconfigure.web."
                + "OAuth2ResourceServerWebSecurityAutoConfiguration")
@EnableMethodSecurity
@Import(ApiExceptionHandler.class)
public class CommonAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    SecurityFilterChain serviceSecurity(HttpSecurity http) throws Exception {
        return http
                // API sans session ni cookie : le jeton voyage dans l'en-tête Authorization.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/internal/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/vehicles/catalog", "/api/categories").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(RoleConverter.create()))
                        .authenticationEntryPoint(SecurityProblemHandlers.unauthorized())
                        .accessDeniedHandler(SecurityProblemHandlers.forbidden()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(SecurityProblemHandlers.unauthorized())
                        .accessDeniedHandler(SecurityProblemHandlers.forbidden()))
                .build();
    }
}
