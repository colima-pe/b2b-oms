package com.colima.oms.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("oms.clients.auth")
public record AuthClientProperties(
        String baseUrl, String clientId, String clientSecret, Duration connectTimeout, Duration readTimeout) {

    // Keeps the secret out of logs
    @Override
    public String toString() {
        return "AuthClientProperties[baseUrl=" + baseUrl + ", clientId=" + clientId + "]";
    }
}
