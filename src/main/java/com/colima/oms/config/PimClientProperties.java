package com.colima.oms.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("oms.clients.pim")
record PimClientProperties(
        String baseUrl, String audience, String scope, Duration connectTimeout, Duration readTimeout) {
}
