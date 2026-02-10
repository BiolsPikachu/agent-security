package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.start.dto.openai.OpenAiChatCompletionRequestDto;
import com.agentsecurity.start.dto.openai.OpenAiChatCompletionResponseDto;
import com.agentsecurity.start.dto.openai.OpenAiChoiceDto;
import com.agentsecurity.start.dto.openai.OpenAiResponseMessageDto;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.service.OpenAiChatAdapterService;
import com.agentsecurity.start.service.OpenAiGatewayResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class OpenAiCompatibleController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final OpenAiChatAdapterService openAiChatAdapterService;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleController(ApiKeyAuthService apiKeyAuthService,
                                      GatewayConcurrencyLimiter concurrencyLimiter,
                                      TraceContextFactory traceContextFactory,
                                      OpenAiChatAdapterService openAiChatAdapterService,
                                      ObjectMapper objectMapper) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.openAiChatAdapterService = openAiChatAdapterService;
        this.objectMapper = objectMapper;
    }

    @PostMapping({
            "/chat/completions",
            "/v1/chat/completions",
            "/openai/v1/chat/completions",
            // Some Dify builds append /v1/chat/completions to an API base that already ends with /v1.
            "/v1/v1/chat/completions"
    })
    public ResponseEntity<?> chatCompletions(@Valid @RequestBody OpenAiChatCompletionRequestDto request,
                                             HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);

        OpenAiGatewayResponse gatewayResponse = concurrencyLimiter.executeModelCall(() -> {
            TraceContext traceContext = traceContextFactory.fromHeaders(servletRequest, request.user());
            return openAiChatAdapterService.process(request, traceContext);
        });

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", gatewayResponse.traceId());
        headers.add("x-policy-action", gatewayResponse.policyAction());
        if (gatewayResponse.policyReason() != null && !gatewayResponse.policyReason().isBlank()) {
            headers.add("x-policy-reason", gatewayResponse.policyReason());
        }
        if (Boolean.TRUE.equals(request.stream())) {
            String eventStream = toEventStream(gatewayResponse.response());
            return ResponseEntity.ok()
                    .headers(headers)
                    .contentType(MediaType.TEXT_EVENT_STREAM)
                    .body(eventStream);
        }
        return ResponseEntity.ok().headers(headers).body(gatewayResponse.response());
    }

    private String toEventStream(OpenAiChatCompletionResponseDto response) {
        OpenAiChoiceDto firstChoice = response.choices() == null || response.choices().isEmpty() ? null : response.choices().get(0);
        OpenAiResponseMessageDto message = firstChoice == null ? null : firstChoice.message();
        String content = message == null || message.content() == null ? "" : message.content();
        String finishReason = firstChoice == null || firstChoice.finishReason() == null
                ? "stop"
                : firstChoice.finishReason();

        StringBuilder stream = new StringBuilder(512);
        appendChunk(stream, buildChunk(response, Map.of("role", "assistant"), null));
        if (!content.isBlank()) {
            appendChunk(stream, buildChunk(response, Map.of("content", content), null));
        }
        appendChunk(stream, buildChunk(response, Map.of(), finishReason));
        stream.append("data: [DONE]\n\n");
        return stream.toString();
    }

    private Map<String, Object> buildChunk(OpenAiChatCompletionResponseDto response,
                                           Map<String, Object> delta,
                                           String finishReason) {
        Map<String, Object> choice = new LinkedHashMap<>();
        choice.put("index", 0);
        choice.put("delta", delta);
        choice.put("finish_reason", finishReason);

        Map<String, Object> chunk = new LinkedHashMap<>();
        chunk.put("id", response.id());
        chunk.put("object", "chat.completion.chunk");
        chunk.put("created", response.created());
        chunk.put("model", response.model());
        chunk.put("choices", List.of(choice));
        return chunk;
    }

    private void appendChunk(StringBuilder stream, Map<String, Object> chunk) {
        stream.append("data: ").append(toJson(chunk)).append("\n\n");
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            return "{}";
        }
    }
}
