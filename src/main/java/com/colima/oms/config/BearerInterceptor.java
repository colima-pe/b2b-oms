package com.colima.oms.config;

import com.colima.oms.service.ServiceTokenProvider;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

// The one place that adds "Authorization: Bearer" to calls between services
record BearerInterceptor(ServiceTokenProvider tokens, String audience, String scope)
        implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        request.getHeaders().setBearerAuth(tokens.token(audience, scope));
        return execution.execute(request, body);
    }
}
