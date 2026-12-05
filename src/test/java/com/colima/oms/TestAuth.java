package com.colima.oms;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

// Fake b2b-auth: publishes its key and gives oms its token for pim
@TestConfiguration(proxyBeanMethods = false)
public class TestAuth {

    public static final String SECRET = "test-secret";
    public static final String PIM_TOKEN = "token-for-b2b-pim";

    private static final KeyPair KEYS = newKeyPair();

    public static final WireMockServer SERVER = start();

    @Bean
    static DynamicPropertyRegistrar authServer() {
        return registry -> {
            registry.add("AUTH_BASE_URL", SERVER::baseUrl);
            registry.add("B2B_OMS_CLIENT_SECRET", () -> SECRET);
        };
    }

    // Token that b2b-auth would give the bff to read orders
    public static String bffToken() {
        Instant now = Instant.now();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), new JWTClaimsSet.Builder()
                .issuer("b2b-auth").subject("b2b-bff").audience("b2b-oms").claim("scope", "orders:read")
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(120))).build());
        try {
            jwt.sign(new RSASSASigner(KEYS.getPrivate()));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private static WireMockServer start() {
        WireMockServer server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        RSAKey key = new RSAKey.Builder((RSAPublicKey) KEYS.getPublic()).keyUse(KeyUse.SIGNATURE).build();
        server.stubFor(get(urlPathEqualTo("/.well-known/jwks.json"))
                .willReturn(okJson(new JWKSet(key).toString())));
        server.stubFor(post(urlPathEqualTo("/oauth/token"))
                .withFormParam("client_id", equalTo("b2b-oms"))
                .withFormParam("client_secret", equalTo(SECRET))
                .withFormParam("audience", equalTo("b2b-pim"))
                .withFormParam("scope", equalTo("stock:reserve"))
                .willReturn(okJson("{\"access_token\":\"" + PIM_TOKEN + "\",\"token_type\":\"Bearer\","
                        + "\"expires_in\":120,\"scope\":\"stock:reserve\"}")));
        return server;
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
}
