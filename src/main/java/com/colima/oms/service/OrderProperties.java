package com.colima.oms.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("oms.orders")
public record OrderProperties(Duration confirmationWindow, Duration commandTtl, Duration reservationRetryAfter) {
}
