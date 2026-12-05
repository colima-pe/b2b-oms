package com.colima.oms.client;

import com.colima.oms.TestAuth;
import com.colima.oms.TestEnvironment;
import com.colima.oms.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;
import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.SimpleRequest;
import com.atlassian.oai.validator.model.SimpleResponse;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.noContent;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@Tag("component")
@Import({TestcontainersConfiguration.class, TestEnvironment.class, TestAuth.class})
@SpringBootTest
class PimClientTest {

    @RegisterExtension
    static final WireMockExtension PIM = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void pimUrl(DynamicPropertyRegistry registry) {
        registry.add("oms.clients.pim.base-url", PIM::baseUrl);
    }

    @Autowired
    PimClient pim;

    // Also checks the token request against the contract of b2b-auth
    @Test
    void callsPimWithTheTokenIssuedForIt() {
        PIM.stubFor(post(anyUrl()).willReturn(noContent()));

        pim.commit("CRT.PE.00000001");

        PIM.verify(postRequestedFor(anyUrl()).withHeader("Authorization", equalTo("Bearer " + TestAuth.PIM_TOKEN)));
        ServeEvent exchange = TestAuth.SERVER.getAllServeEvents().stream()
                .filter(event -> event.getRequest().getUrl().equals("/oauth/token"))
                .findFirst().orElseThrow();
        var report = OpenApiInteractionValidator.createFor("contracts/auth-token.yaml").build().validate(
                SimpleRequest.Builder.post(exchange.getRequest().getUrl())
                        .withContentType(exchange.getRequest().getHeader("Content-Type"))
                        .withBody(exchange.getRequest().getBodyAsString())
                        .build(),
                SimpleResponse.Builder.status(exchange.getResponse().getStatus())
                        .withContentType("application/json")
                        .withBody(exchange.getResponse().getBodyAsString())
                        .build());
        assertThat(report.hasErrors()).as(report.getMessages().toString()).isFalse();
    }
}
