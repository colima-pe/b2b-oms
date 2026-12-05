package com.colima.oms;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;

// Answers of b2b-pim used by the tests
public final class TestPim {

    private TestPim() {
    }

    public static ResponseDefinitionBuilder reserved() {
        return okJson("""
                {"orderId":"x","status":"RESERVED","lines":[
                  {"productId":1,"sku":"CEM-001","name":"Cemento","quantity":10,"unitPrice":29.50}]}
                """);
    }

    public static ResponseDefinitionBuilder rejected(String reason) {
        return aResponse().withStatus(409).withHeader("Content-Type", "application/problem+json")
                .withBody("{\"status\":409,\"reason\":\"" + reason + "\"}");
    }
}
