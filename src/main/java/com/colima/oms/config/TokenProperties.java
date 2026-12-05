package com.colima.oms.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.time.Duration;

@ConfigurationProperties("oms.tokens")
record TokenProperties(String issuer, Duration lifetime, Resource privateKey) {
}
