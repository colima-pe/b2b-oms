package com.colima.oms.service;

import com.colima.oms.client.AuthClient;
import com.colima.oms.config.AuthClientProperties;
import com.colima.oms.exception.ServiceTokenUnavailableException;
import com.colima.oms.model.ServiceToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Keeps one token per target and asks b2b-auth for another shortly before it expires
@Component
public class ServiceTokenProvider {

    private static final Duration MARGIN = Duration.ofSeconds(30);

    private final AuthClient auth;
    private final AuthClientProperties properties;
    private final Clock clock;
    private final Map<String, Cached> tokens = new ConcurrentHashMap<>();

    @Autowired
    public ServiceTokenProvider(AuthClient auth, AuthClientProperties properties) {
        this(auth, properties, Clock.systemUTC());
    }

    ServiceTokenProvider(AuthClient auth, AuthClientProperties properties, Clock clock) {
        this.auth = auth;
        this.properties = properties;
        this.clock = clock;
    }

    public String token(String audience, String scope) {
        return tokens.compute(audience + " " + scope, (target, cached) ->
                cached != null && clock.instant().isBefore(cached.renewAt()) ? cached : request(audience, scope)).value();
    }

    private Cached request(String audience, String scope) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("audience", audience);
        form.add("scope", scope);
        Instant asked = clock.instant();
        try {
            ServiceToken token = auth.serviceToken(form);
            return new Cached(token.accessToken(), asked.plusSeconds(token.expiresIn()).minus(MARGIN));
        } catch (RestClientException e) {
            throw new ServiceTokenUnavailableException(audience, e);
        }
    }

    private record Cached(String value, Instant renewAt) {
    }
}
