package com.agentsecurity.start;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.start.exception.UnauthorizedException;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

class ApiKeyAuthServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldAuthorizeJwtWithToolScope() throws Exception {
        GatewayRuntimeProperties properties = new GatewayRuntimeProperties();
        properties.getAuth().setMode("jwt");
        properties.getAuth().getJwt().setSecret("jwt-test-secret");
        properties.getAuth().getRbac().setToolInvokeRoles(List.of("service"));

        String token = createJwt(
                Map.of("alg", "HS256", "typ", "JWT"),
                Map.of(
                        "sub", "service-user",
                        "roles", List.of("service"),
                        "allowed_tools", List.of("weather.lookup"),
                        "tenant_id", "tenant-a"
                ),
                properties.getAuth().getJwt().getSecret()
        );

        ApiKeyAuthService authService = new ApiKeyAuthService(properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/tools/weather.lookup/invoke");
        request.addHeader("Authorization", "Bearer " + token);
        request.addHeader("x-tenant-id", "tenant-a");

        Assertions.assertDoesNotThrow(() -> authService.assertAuthorized(request));
    }

    @Test
    void shouldDenyWhenToolOutOfScope() throws Exception {
        GatewayRuntimeProperties properties = new GatewayRuntimeProperties();
        properties.getAuth().setMode("jwt");
        properties.getAuth().getJwt().setSecret("jwt-test-secret");
        properties.getAuth().getRbac().setToolInvokeRoles(List.of("service"));

        String token = createJwt(
                Map.of("alg", "HS256", "typ", "JWT"),
                Map.of(
                        "sub", "service-user",
                        "roles", List.of("service"),
                        "allowed_tools", List.of("db.query"),
                        "tenant_id", "tenant-a"
                ),
                properties.getAuth().getJwt().getSecret()
        );

        ApiKeyAuthService authService = new ApiKeyAuthService(properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/tools/weather.lookup/invoke");
        request.addHeader("Authorization", "Bearer " + token);
        request.addHeader("x-tenant-id", "tenant-a");

        Assertions.assertThrows(UnauthorizedException.class, () -> authService.assertAuthorized(request));
    }

    @Test
    void shouldRequireOperatorRoleForControlApis() {
        GatewayRuntimeProperties properties = new GatewayRuntimeProperties();
        properties.getAuth().setMode("api-key");
        properties.getAuth().setApiKeys(List.of("control-key"));
        properties.getAuth().getRbac().setOperatorRoles(List.of("ops"));

        ApiKeyAuthService authService = new ApiKeyAuthService(properties, objectMapper);

        MockHttpServletRequest denied = new MockHttpServletRequest("GET", "/v1/control/overview");
        denied.addHeader("Authorization", "Bearer control-key");
        denied.addHeader("x-roles", "user");
        Assertions.assertThrows(UnauthorizedException.class, () -> authService.assertAuthorized(denied));

        MockHttpServletRequest allowed = new MockHttpServletRequest("GET", "/v1/control/overview");
        allowed.addHeader("Authorization", "Bearer control-key");
        allowed.addHeader("x-roles", "ops");
        Assertions.assertDoesNotThrow(() -> authService.assertAuthorized(allowed));
    }

    @Test
    void shouldDenyTenantMismatchFromQueryParam() throws Exception {
        GatewayRuntimeProperties properties = new GatewayRuntimeProperties();
        properties.getAuth().setMode("jwt");
        properties.getAuth().getJwt().setSecret("jwt-test-secret");
        properties.getAuth().getRbac().setOperatorRoles(List.of("ops"));

        String token = createJwt(
                Map.of("alg", "HS256", "typ", "JWT"),
                Map.of(
                        "sub", "ops-user",
                        "roles", List.of("ops"),
                        "tenant_id", "tenant-a"
                ),
                properties.getAuth().getJwt().getSecret()
        );

        ApiKeyAuthService authService = new ApiKeyAuthService(properties, objectMapper);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/control/overview");
        request.addHeader("Authorization", "Bearer " + token);
        request.addParameter("tenantId", "tenant-b");

        Assertions.assertThrows(UnauthorizedException.class, () -> authService.assertAuthorized(request));
    }

    @Test
    void shouldRejectRequestedCallerRoleEscalation() {
        GatewayRuntimeProperties properties = new GatewayRuntimeProperties();
        ApiKeyAuthService authService = new ApiKeyAuthService(properties, objectMapper);
        AuthPrincipal principal = new AuthPrincipal(
                "jwt",
                "user-1",
                "user-1",
                "tenant-a",
                "agent-a",
                java.util.Set.of("service"),
                java.util.Set.of(),
                java.util.Set.of(),
                java.util.Set.of(),
                java.util.Map.of()
        );

        Assertions.assertEquals("service", authService.resolveCallerRole(principal, "service"));
        Assertions.assertThrows(UnauthorizedException.class, () -> authService.resolveCallerRole(principal, "admin"));
    }

    private String createJwt(Map<String, Object> header,
                             Map<String, Object> payload,
                             String secret) throws Exception {
        String encodedHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(objectMapper.writeValueAsBytes(header));
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(objectMapper.writeValueAsBytes(payload));

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signature = mac.doFinal((encodedHeader + "." + encodedPayload).getBytes(StandardCharsets.UTF_8));
        String encodedSignature = Base64.getUrlEncoder().withoutPadding().encodeToString(signature);

        return encodedHeader + "." + encodedPayload + "." + encodedSignature;
    }
}
