package com.colima.oms;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

// Topics and a maintenance task that only runs when a test calls it
@TestConfiguration(proxyBeanMethods = false)
public class TestEnvironment {

    @Bean
    static DynamicPropertyRegistrar testProperties() {
        return registry -> registry.add("oms.orders.maintenance-interval", () -> "1h");
    }

    @Bean
    NewTopic commands() {
        return new NewTopic("oms.order-commands", 1, (short) 1);
    }

    @Bean
    NewTopic deadLetters() {
        return new NewTopic("oms.order-commands.dlt", 1, (short) 1);
    }

    @Bean
    NewTopic events() {
        return new NewTopic("oms.order-events", 1, (short) 1);
    }

    @Bean
    NewTopic replies() {
        return new NewTopic("oms.order-replies", 1, (short) 1);
    }
}
