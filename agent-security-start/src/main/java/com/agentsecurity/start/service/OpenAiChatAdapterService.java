package com.agentsecurity.start.service;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.model.ChatMessage;
import com.agentsecurity.common.model.ModelRequest;
import com.agentsecurity.common.model.ToolCall;
import com.agentsecurity.model.service.ModelGatewayResult;
import com.agentsecurity.model.service.SecureModelGatewayService;
import com.agentsecurity.start.dto.openai.OpenAiChatCompletionRequestDto;
import com.agentsecurity.start.dto.openai.OpenAiChatCompletionResponseDto;
import com.agentsecurity.start.dto.openai.OpenAiChoiceDto;
import com.agentsecurity.start.dto.openai.OpenAiResponseMessageDto;
import com.agentsecurity.start.dto.openai.OpenAiToolCallDto;
import com.agentsecurity.start.dto.openai.OpenAiToolCallFunctionDto;
import com.agentsecurity.start.dto.openai.OpenAiUsageDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class OpenAiChatAdapterService {

    private static final TypeReference<List<Map<String, Object>>> MAP_LIST_TYPE = new TypeReference<>() {
    };

    private final SecureModelGatewayService modelGatewayService;
    private final ObjectMapper objectMapper;

    public OpenAiChatAdapterService(SecureModelGatewayService modelGatewayService, ObjectMapper objectMapper) {
        this.modelGatewayService = modelGatewayService;
        this.objectMapper = objectMapper;
    }

    public OpenAiGatewayResponse process(OpenAiChatCompletionRequestDto request, TraceContext traceContext) {
        List<ChatMessage> messages = request.messages().stream()
                .map(message -> new ChatMessage(message.role(), flattenMessageContent(message.content(), message.toolCalls())))
                .toList();

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("platform", "openai-compatible");
        if (request.tools() != null && !request.tools().isEmpty()) {
            metadata.put("tools", objectMapper.convertValue(request.tools(), MAP_LIST_TYPE));
        }
        if (request.toolChoice() != null) {
            metadata.put("tool_choice", request.toolChoice());
        }
        if (request.user() != null && !request.user().isBlank()) {
            metadata.put("user", request.user());
        }

        ModelRequest modelRequest = new ModelRequest(
                request.model(),
                messages,
                request.temperature() == null ? 0.2 : request.temperature(),
                request.maxTokens() == null ? 1024 : request.maxTokens(),
                metadata
        );

        ModelGatewayResult gatewayResult = modelGatewayService.process(modelRequest, traceContext);
        List<OpenAiToolCallDto> toolCalls = gatewayResult.response().toolCalls().stream().map(this::toOpenAiToolCall).toList();

        OpenAiResponseMessageDto responseMessage = new OpenAiResponseMessageDto(
                "assistant",
                gatewayResult.response().content(),
                toolCalls.isEmpty() ? null : toolCalls
        );

        String finishReason = mapFinishReason(gatewayResult.response().finishReason(), !toolCalls.isEmpty());
        OpenAiChoiceDto choice = new OpenAiChoiceDto(0, responseMessage, finishReason);

        int promptTokens = estimateTokens(modelRequest.messages().stream().map(ChatMessage::content).toList());
        int completionTokens = estimateTokens(List.of(gatewayResult.response().content()))
                + estimateTokens(toolCalls.stream().map(call -> call.function().arguments()).toList());

        OpenAiUsageDto usage = new OpenAiUsageDto(promptTokens, completionTokens, promptTokens + completionTokens);
        OpenAiChatCompletionResponseDto response = new OpenAiChatCompletionResponseDto(
                "chatcmpl-" + UUID.randomUUID(),
                "chat.completion",
                Instant.now().getEpochSecond(),
                request.model(),
                List.of(choice),
                usage
        );
        return new OpenAiGatewayResponse(
                traceContext.traceId(),
                response,
                gatewayResult.policyDecision().action().name(),
                gatewayResult.policyDecision().reason()
        );
    }

    private OpenAiToolCallDto toOpenAiToolCall(ToolCall toolCall) {
        String arguments;
        try {
            arguments = objectMapper.writeValueAsString(toolCall.arguments());
        } catch (JsonProcessingException exception) {
            arguments = "{}";
        }

        return new OpenAiToolCallDto(
                "call_" + UUID.randomUUID().toString().replace("-", ""),
                "function",
                new OpenAiToolCallFunctionDto(toolCall.name(), arguments)
        );
    }

    private String flattenMessageContent(Object content, List<OpenAiToolCallDto> toolCalls) {
        if (content == null) {
            if (toolCalls == null || toolCalls.isEmpty()) {
                return "";
            }
            return "[assistant invoked tools: " + toolCalls.stream()
                    .map(call -> call.function() == null ? "unknown" : call.function().name())
                    .toList() + "]";
        }
        if (content instanceof String text) {
            return text;
        }

        if (content instanceof List<?> list) {
            List<String> merged = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    Object type = map.get("type");
                    if ("text".equals(type) || "input_text".equals(type)) {
                        Object text = map.get("text");
                        if (text != null) {
                            merged.add(text.toString());
                        }
                    }
                } else if (item != null) {
                    merged.add(item.toString());
                }
            }
            return String.join("\n", merged);
        }

        try {
            return objectMapper.writeValueAsString(content);
        } catch (JsonProcessingException exception) {
            return content.toString();
        }
    }

    private String mapFinishReason(String internalFinishReason, boolean hasToolCalls) {
        if (hasToolCalls) {
            return "tool_calls";
        }
        if ("blocked".equalsIgnoreCase(internalFinishReason) || "requires_confirmation".equalsIgnoreCase(internalFinishReason)) {
            return "content_filter";
        }
        if ("timeout".equalsIgnoreCase(internalFinishReason)) {
            return "length";
        }
        return "stop";
    }

    private int estimateTokens(List<String> contents) {
        int chars = contents.stream().filter(value -> value != null).mapToInt(String::length).sum();
        return Math.max(1, chars / 4);
    }
}
