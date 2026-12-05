package com.colima.oms.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.security.converter.RsaKeyConverters;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.function.BiFunction;

// Signs the short-lived token oms presents to another service
final class ServiceTokenSigner implements BiFunction<String, String, String> {

    private final TokenProperties properties;
    private final RSASSASigner signer;

    ServiceTokenSigner(TokenProperties properties) {
        this.properties = properties;
        try (InputStream input = properties.privateKey().getInputStream()) {
            this.signer = new RSASSASigner(RsaKeyConverters.pkcs8().convert(input));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the oms private key", e);
        }
    }

    @Override
    public String apply(String audience, String scope) {
        Instant now = Instant.now();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), new JWTClaimsSet.Builder()
                .issuer(properties.issuer())
                .audience(audience)
                .claim("scope", scope)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(properties.lifetime())))
                .jwtID(UUID.randomUUID().toString())
                .build());
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot sign the token", e);
        }
        return jwt.serialize();
    }
}
