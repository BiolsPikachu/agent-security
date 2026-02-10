package com.agentsecurity.start.platform;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.start.security.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;

public class TraceContextFactory {

    private static final String REQUEST_PRINCIPAL_ATTR = "agent.security.auth.principal";

    private final GatewayRuntimeProperties properties;

    public TraceContextFactory(GatewayRuntimeProperties properties) {
        this.properties = properties;
    }

    public TraceContext fromHeaders(HttpServletRequest request, String requestUser) {
        AuthPrincipal principal = request.getAttribute(REQUEST_PRINCIPAL_ATTR) instanceof AuthPrincipal value
                ? value
                : null;
        String traceId = firstNonBlank(
                request.getHeader("x-trace-id"),
                request.getHeader("x-request-id"),
                request.getHeader("x-dify-conversation-id"),
                request.getHeader("x-dify-chat-id")
        );

        String tenantId = firstNonBlank(
                request.getHeader("x-tenant-id"),
                principal == null ? null : principal.tenantId(),
                properties.getGateway().getDefaultTenantId()
        );
        String agentId = firstNonBlank(
                request.getHeader("x-agent-id"),
                request.getHeader("x-dify-app-id"),
                principal == null ? null : principal.agentId(),
                properties.getGateway().getDefaultAgentId()
        );
        String sessionId = firstNonBlank(request.getHeader("x-session-id"), request.getHeader("x-dify-conversation-id"), traceId);
        String userId = firstNonBlank(requestUser, request.getHeader("x-user-id"), principal == null ? null : principal.userId(), "anonymous");

        TraceContext.Builder builder = TraceContext.builder()
                .traceId(traceId)
                .tenantId(tenantId)
                .agentId(agentId)
                .sessionId(sessionId)
                .userId(userId);
        if (principal != null) {
            builder.tag("authType", principal.authType());
            builder.tag("authSubject", principal.subject());
            builder.tag("authRoles", String.join(",", principal.roles()));
        }
        return builder.build();
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
