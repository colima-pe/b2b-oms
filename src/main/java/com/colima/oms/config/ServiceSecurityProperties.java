package com.colima.oms.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.time.Duration;
import java.util.List;
import java.util.Set;

@ConfigurationProperties("oms.security")
record ServiceSecurityProperties(String audience, Duration maxTokenLifetime, List<Caller> callers) {

    record Caller(String issuer, Resource publicKey, Set<String> scopes) {
    }
}
