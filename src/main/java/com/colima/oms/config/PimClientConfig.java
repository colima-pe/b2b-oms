package com.colima.oms.config;

import com.colima.oms.client.PimClient;
import com.colima.oms.service.ServiceTokenProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.net.http.HttpClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PimClientProperties.class)
class PimClientConfig {

    // Every request carries a token that only b2b-pim accepts
    @Bean
    PimClient pimClient(RestClient.Builder builder, PimClientProperties properties, ServiceTokenProvider tokens) {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(properties.readTimeout());
        RestClient client = builder
                .baseUrl(properties.baseUrl())
                .requestFactory(requests)
                .requestInterceptor(new BearerInterceptor(tokens, properties.audience(), properties.scope()))
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client))
                .build()
                .createClient(PimClient.class);
    }
}
