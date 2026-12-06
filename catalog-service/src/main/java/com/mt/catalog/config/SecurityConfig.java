package com.mt.catalog.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http,
            JsonAuthenticationEntryPoint entryPoint,
            JsonAccessDeniedHandler deniedHandler) throws Exception {
        log.info("[SECURITY] Building the filter chain. Rules are checked top to bottom and the first match wins: "
                + "GET /products/** public, other /products methods need ROLE_ADMIN, /actuator/health public, rest denied");
        http
                .csrf(csrf -> csrf.disable()) // stateless API, no cookies or sessions
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/products", "/products/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/skus").permitAll()
                        .requestMatchers("/products", "/products/**", "/skus", "/skus/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler));
        return http.build();
    }

    // Turns a verified token into a Spring Authentication. Our 'roles' claim
    // already holds values like
    // "ROLE_ADMIN", so we read that claim and add no extra prefix.
    private Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("");

        JwtAuthenticationConverter delegate = new JwtAuthenticationConverter();
        delegate.setJwtGrantedAuthoritiesConverter(authorities);

        return jwt -> {
            AbstractAuthenticationToken auth = delegate.convert(jwt);
            log.debug("[AUTH] Token accepted (signature, expiry and issuer are valid): sub={}, iss={}, expires={}, "
                    + "roles claim={}, granted authorities={}",
                    jwt.getSubject(), jwt.getClaimAsString("iss"), jwt.getExpiresAt(),
                    jwt.getClaimAsStringList("roles"), auth.getAuthorities());
            return auth;
        };
    }
}