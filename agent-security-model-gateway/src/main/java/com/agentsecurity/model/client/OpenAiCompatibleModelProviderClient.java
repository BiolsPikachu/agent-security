package com.agentsecurity.model.client;

import com.agentsecurity.common.model.ChatMessage;
import com.agentsecurity.common.model.ModelRequest;
import com.agentsecurity.common.model.ModelResponse;
import com.agentsecurity.common.model.ToolCall;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class OpenAiCompatibleModelProviderClient implements ModelProviderClient {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final URI completionEndpoint;
    private final String apiKey;

    public OpenAiCompatibleModelProviderClient(String baseUrl,
                                               String apiKey,
                                               Duration connectTimeout,
                                               Duration readTimeout,
                                               ObjectMapper objectMapper) {
        this.apiKey = apiKey;
        this.objectMapper = objectMapper == null ? new ObjectMapper() : objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout == null ? Duration.ofSeconds(3) : connectTimeout)
                .build();
        this.completionEndpoint = resolveCompletionEndpoint(baseUrl);
        this.readTimeout = readTimeout == null ? Duration.ofSeconds(15) : readTimeout;
    }

    private final Duration readTimeout;

    @Override
    public ModelResponse chat(ModelRequest request) {
        try {
            Map<String, Object> body = buildRequestBody(request);
            String jsonBody = objectMapper.writeValueAsString(body);

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(completionEndpoint)
                    .timeout(readTimeout)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody));

            if (apiKey != null && !apiKey.isBlank()) {
                builder.header("Authorization", "Bearer " + apiKey);
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("upstream model call failed, code=" + response.statusCode() + ", body=" + truncate(response.body()));
            }
            return parseResponse(response.body(), request.model());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("failed to call upstream model provider", exception);
        } catch (IOException exception) {
            throw new RuntimeException("failed to call upstream model provider", exception);
        }
    }

    private Map<String, Object> buildRequestBody(ModelRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.model());
        body.put("messages", request.messages().stream()
                .map(message -> Map.of("role", message.role(), "content", message.content()))
                .toList());
        body.put("temperature", request.temperature());
        body.put("max_tokens", request.maxTokens());

        putIfPresent(request.metadata(), body, "tools");
        putIfPresent(request.metadata(), body, "tool_choice");
        putIfPresent(request.metadata(), body, "user");
        return body;
    }

    private void putIfPresent(Map<String, Object> metadata, Map<String, Object> body, String key) {
        if (metadata == null) {
            return;
        }
        Object value = metadata.get(key);
        if (value != null) {
            body.put(key, value);
        }
    }

    private ModelResponse parseResponse(String rawResponse, String requestedModel) throws JsonProcessingException {
        JsonNode root = objectMapper.readTree(rawResponse);
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            return new ModelResponse("", List.of(), "stop", Map.of("raw", rawResponse));
        }

        JsonNode firstChoice = choices.get(0);
        JsonNode message = firstChoice.path("message");
        String content = message.path("content").asText("");
        String finishReason = firstChoice.path("finish_reason").asText("stop");
        List<ToolCall> toolCalls = parseToolCalls(message.path("tool_calls"));

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("id", root.path("id").asText(""));
        metadata.put("model", root.path("model").asText(requestedModel));
        if (root.has("usage")) {
            metadata.put("usage", objectMapper.convertValue(root.get("usage"), MAP_TYPE));
        }

        return new ModelResponse(content, toolCalls, finishReason, metadata);
    }

    private List<ToolCall> parseToolCalls(JsonNode toolCallsNode) throws JsonProcessingException {
        if (!toolCallsNode.isArray() || toolCallsNode.isEmpty()) {
            return List.of();
        }

        return java.util.stream.StreamSupport.stream(toolCallsNode.spliterator(), false)
                .map(node -> {
                    String name = node.path("function").path("name").asText("unknown_tool");
                    String argumentsText = node.path("function").path("arguments").asText("{}");
                    Map<String, Object> arguments = parseArguments(argumentsText);
                    return new ToolCall(name, arguments);
                })
                .toList();
    }

    private Map<String, Object> parseArguments(String argumentsText) {
        if (argumentsText == null || argumentsText.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(argumentsText, MAP_TYPE);
        } catch (Exception exception) {
            return Map.of("raw", argumentsText);
        }
    }

    private URI resolveCompletionEndpoint(String baseUrl) {
        Objects.requireNonNull(baseUrl, "baseUrl cannot be null");
        String normalized = baseUrl.trim();
        if (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }

        String endpoint;
        if (normalized.endsWith("/chat/completions")) {
            endpoint = normalized;
        } else if (normalized.endsWith("/v1")) {
            endpoint = normalized + "/chat/completions";
        } else {
            endpoint = normalized + "/v1/chat/completions";
        }

        try {
            return new URI(endpoint);
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("invalid baseUrl for openai-compatible provider: " + baseUrl, exception);
        }
    }

    private String truncate(String text) {
        if (text == null || text.length() <= 300) {
            return text;
        }
        return text.substring(0, 300) + "...";
    }
}
