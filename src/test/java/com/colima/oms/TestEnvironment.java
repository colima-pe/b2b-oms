package com.colima.oms;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

// Throwaway keys, topics and a maintenance task that only runs when a test calls it
@TestConfiguration(proxyBeanMethods = false)
public class TestEnvironment {

    public static final KeyPair BFF_KEYS = newKeyPair();
    public static final KeyPair OMS_KEYS = newKeyPair();

    @Bean
    static DynamicPropertyRegistrar testProperties() {
        String bffPublic = "file:" + write("PUBLIC KEY", BFF_KEYS.getPublic().getEncoded());
        String omsPrivate = "file:" + write("PRIVATE KEY", OMS_KEYS.getPrivate().getEncoded());
        return registry -> {
            registry.add("BFF_PUBLIC_KEY_LOCATION", () -> bffPublic);
            registry.add("OMS_PRIVATE_KEY_LOCATION", () -> omsPrivate);
            registry.add("oms.orders.maintenance-interval", () -> "1h");
        };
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
    NewTopic replies() {
        return new NewTopic("oms.order-replies", 1, (short) 1);
    }

    private static KeyPair newKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path write(String type, byte[] key) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(key);
        try {
            Path file = Files.createTempFile("oms", ".pem");
            file.toFile().deleteOnExit();
            return Files.writeString(file, "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
