package com.mt.order.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class CatalogClientConfig {

    @Bean
    RestClient catalogRestClient(@Value("${catalog.base-url}") String baseUrl,
                                 @Value("${catalog.connect-timeout-ms}") long connectTimeoutMs,
                                 @Value("${catalog.read-timeout-ms}") long readTimeoutMs) {
        // Timeouts are not optional. Without them, one hung catalog would hang every cart request.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }
}