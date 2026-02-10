package com.agentsecurity.start.service.control;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

public class DifyServiceCatalogSyncService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final int readTimeoutMillis;

    public DifyServiceCatalogSyncService(GatewayRuntimeProperties properties,
                                         ObjectMapper objectMapper) {
        GatewayRuntimeProperties.Control.DifySync sync = properties.getControl().getDifySync();
        int connectTimeout = Math.max(500, sync.getConnectTimeoutMillis());
        this.readTimeoutMillis = Math.max(1000, sync.getReadTimeoutMillis());
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeout))
                .build();
    }

    public Map<String, Object> fetchParameters(String baseUrl,
                                               String apiKey,
                                               Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(resolveParametersEndpoint(baseUrl))
                    .timeout(Duration.ofMillis(readTimeoutMillis))
                    .header("Content-Type", "application/json")
                    .GET();

            if (apiKey != null && !apiKey.isBlank()) {
                builder.header("Authorization", "Bearer " + apiKey);
            }

            if (headers != null && !headers.isEmpty()) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) {
                        continue;
                    }
                    String key = entry.getKey().trim();
                    String value = entry.getValue().trim();
                    if (key.isBlank() || value.isBlank()) {
                        continue;
                    }
                    if ("authorization".equalsIgnoreCase(key)) {
                        continue;
                    }
                    builder.header(key, value);
                }
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalArgumentException(
                        "dify service api call failed: status=" + response.statusCode() + ", body=" + truncate(response.body())
                );
            }

            Map<String, Object> payload = objectMapper.readValue(response.body(), MAP_TYPE);
            if (payload == null) {
                return Map.of();
            }
            return new LinkedHashMap<>(payload);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("interrupted while calling dify service api", exception);
        } catch (IOException exception) {
            throw new RuntimeException("failed to call dify service api", exception);
        }
    }

    private URI resolveParametersEndpoint(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("platform connection baseUrl is empty");
        }

        String normalized = baseUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }

        String endpoint;
        if (normalized.endsWith("/v1")) {
            endpoint = normalized + "/parameters";
        } else if (normalized.endsWith("/v1/parameters")) {
            endpoint = normalized;
        } else {
            endpoint = normalized + "/v1/parameters";
        }

        try {
            return new URI(endpoint);
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("invalid dify base url: " + baseUrl, exception);
        }
    }

    private String truncate(String body) {
        if (body == null || body.length() <= 400) {
            return body;
        }
        return body.substring(0, 400) + "...";
    }
}
