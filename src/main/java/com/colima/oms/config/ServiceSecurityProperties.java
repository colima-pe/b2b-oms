package com.colima.oms.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.Set;

@ConfigurationProperties("oms.security")
record ServiceSecurityProperties(
        String audience, String issuer, String jwksUri, Duration maxTokenLifetime, List<Caller> callers) {

    record Caller(String client, Set<String> scopes) {
    }
}
