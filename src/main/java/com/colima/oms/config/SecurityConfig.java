package com.colima.oms.config;

import com.nimbusds.jwt.JWTParser;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.interfaces.RSAPublicKey;
import java.text.ParseException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ServiceSecurityProperties.class)
class SecurityConfig {

    private static final String ORDERS_READ = "SCOPE_orders:read";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ServiceSecurityProperties properties) throws Exception {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> authorities(jwt, properties));
        converter.setPrincipalClaimName("iss");
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health/**", "/error").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/orders/**").hasAuthority(ORDERS_READ)
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .build();
    }

    // Each caller is verified with its own public key
    @Bean
    JwtDecoder jwtDecoder(ServiceSecurityProperties properties) {
        Map<String, JwtDecoder> decoders = properties.callers().stream().collect(Collectors.toMap(
                ServiceSecurityProperties.Caller::issuer, caller -> decoderFor(caller, properties)));
        return token -> {
            JwtDecoder decoder = decoders.get(unverifiedIssuer(token));
            if (decoder == null) {
                throw new BadJwtException("Unknown issuer");
            }
            return decoder.decode(token);
        };
    }

    private static JwtDecoder decoderFor(ServiceSecurityProperties.Caller caller, ServiceSecurityProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(readKey(caller)).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(caller.issuer()),
                claims(jwt -> jwt.getAudience() != null && jwt.getAudience().contains(properties.audience()), "audience"),
                claims(jwt -> shortLived(jwt, properties.maxTokenLifetime()), "lifetime")));
        return decoder;
    }

    private static OAuth2TokenValidator<Jwt> claims(Function<Jwt, Boolean> rule, String name) {
        return jwt -> rule.apply(jwt)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid " + name, null));
    }

    private static boolean shortLived(Jwt jwt, Duration max) {
        return jwt.getIssuedAt() != null && jwt.getExpiresAt() != null
                && Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()).compareTo(max) <= 0;
    }

    // A caller only gets the scopes configured for it
    private static Collection<GrantedAuthority> authorities(Jwt jwt, ServiceSecurityProperties properties) {
        String issuer = jwt.getClaimAsString("iss");
        Set<String> allowed = properties.callers().stream()
                .filter(caller -> caller.issuer().equals(issuer))
                .flatMap(caller -> caller.scopes().stream())
                .collect(Collectors.toSet());
        String requested = jwt.getClaimAsString("scope");
        List<String> scopes = requested == null ? List.of() : Arrays.asList(requested.split(" "));
        return scopes.stream()
                .filter(allowed::contains)
                .<GrantedAuthority>map(scope -> new SimpleGrantedAuthority("SCOPE_" + scope))
                .toList();
    }

    private static String unverifiedIssuer(String token) {
        try {
            String issuer = JWTParser.parse(token).getJWTClaimsSet().getIssuer();
            return issuer == null ? "" : issuer;
        } catch (ParseException e) {
            throw new BadJwtException("Malformed token", e);
        }
    }

    private static RSAPublicKey readKey(ServiceSecurityProperties.Caller caller) {
        try (InputStream input = caller.publicKey().getInputStream()) {
            return RsaKeyConverters.x509().convert(input);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the public key of " + caller.issuer(), e);
        }
    }
}
