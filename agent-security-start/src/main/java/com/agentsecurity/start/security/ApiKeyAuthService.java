package com.agentsecurity.start.security;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.start.exception.UnauthorizedException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ApiKeyAuthService {

    private static final String REQUEST_PRINCIPAL_ATTR = "agent.security.auth.principal";
    private static final Pattern JWT_PATTERN = Pattern.compile("^[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+$");

    private final GatewayRuntimeProperties properties;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthService(GatewayRuntimeProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public AuthPrincipal assertAuthorized(HttpServletRequest request) {
        return assertAuthorized(request, resolveRequiredRoles(request));
    }

    public AuthPrincipal assertAuthorized(HttpServletRequest request, List<String> requiredRoles) {
        if (!properties.getAuth().isEnabled()) {
            AuthPrincipal principal = AuthPrincipal.anonymous();
            request.setAttribute(REQUEST_PRINCIPAL_ATTR, principal);
            return principal;
        }

        AuthPrincipal principal = authenticate(request);
        enforceRbac(principal, requiredRoles, request.getRequestURI());
        enforceAbac(principal, request);

        request.setAttribute(REQUEST_PRINCIPAL_ATTR, principal);
        return principal;
    }

    public AuthPrincipal currentPrincipal(HttpServletRequest request) {
        Object value = request.getAttribute(REQUEST_PRINCIPAL_ATTR);
        if (value instanceof AuthPrincipal principal) {
            return principal;
        }
        return AuthPrincipal.anonymous();
    }

    public String resolveCallerRole(AuthPrincipal principal, String requestedRole) {
        String normalizedRequested = normalize(requestedRole);
        if (!properties.getAuth().isEnabled()) {
            return normalizedRequested.isBlank() ? "service" : normalizedRequested;
        }

        AuthPrincipal resolvedPrincipal = principal == null ? AuthPrincipal.anonymous() : principal;
        Set<String> roles = resolvedPrincipal.roles();

        if (!normalizedRequested.isBlank()) {
            if (!roles.isEmpty() && !roles.contains(normalizedRequested)) {
                throw new UnauthorizedException("abac denied: caller role is not granted");
            }
            return normalizedRequested;
        }

        if (roles.isEmpty()) {
            return "service";
        }

        List<String> rolePriority = List.of("admin", "security", "ops", "service", "user", "anonymous");
        for (String role : rolePriority) {
            if (roles.contains(role)) {
                return role;
            }
        }
        return roles.iterator().next();
    }

    public String resolveTenantId(AuthPrincipal principal, String requestedTenantId, String fallbackTenantId) {
        String candidate = firstNonBlank(requestedTenantId, fallbackTenantId);
        if (!properties.getAuth().isEnabled()) {
            return candidate;
        }
        if (principal == null || principal.tenantId() == null || principal.tenantId().isBlank()) {
            return candidate;
        }
        if (requestedTenantId == null || requestedTenantId.isBlank()) {
            return principal.tenantId();
        }
        if (!principal.tenantId().equalsIgnoreCase(requestedTenantId)) {
            throw new UnauthorizedException("abac denied: tenant mismatch");
        }
        return requestedTenantId;
    }

    public String resolveAgentId(AuthPrincipal principal, String requestedAgentId, String fallbackAgentId) {
        String candidate = firstNonBlank(requestedAgentId, fallbackAgentId);
        if (!properties.getAuth().isEnabled()) {
            return candidate;
        }
        if (principal == null || principal.agentId() == null || principal.agentId().isBlank()) {
            return candidate;
        }
        if (requestedAgentId == null || requestedAgentId.isBlank()) {
            return principal.agentId();
        }
        if (properties.getAuth().getAbac().isEnforceAgentMatch() && !principal.agentId().equalsIgnoreCase(requestedAgentId)) {
            throw new UnauthorizedException("abac denied: agent mismatch");
        }
        return requestedAgentId;
    }

    private AuthPrincipal authenticate(HttpServletRequest request) {
        String mode = normalize(properties.getAuth().getMode());

        AuthPrincipal mtlsPrincipal = buildMtlsPrincipal(request);
        boolean mtlsRequired = properties.getAuth().isRequireMtls()
                || "mtls".equals(mode)
                || "jwt-mtls".equals(mode);

        AuthPrincipal basePrincipal;
        switch (mode) {
            case "api-key" -> basePrincipal = authenticateApiKey(request);
            case "jwt" -> basePrincipal = authenticateJwt(request);
            case "mtls" -> basePrincipal = mtlsPrincipal;
            case "jwt-mtls" -> basePrincipal = authenticateJwt(request);
            case "hybrid" -> basePrincipal = authenticateHybrid(request);
            default -> basePrincipal = authenticateHybrid(request);
        }

        if (basePrincipal == null && mtlsPrincipal != null && "hybrid".equals(mode)) {
            basePrincipal = mtlsPrincipal;
        }

        if (basePrincipal == null) {
            throw new UnauthorizedException("authentication failed");
        }

        if (mtlsRequired && mtlsPrincipal == null) {
            throw new UnauthorizedException("mTLS certificate required");
        }

        if (mtlsPrincipal != null && !"mtls".equals(mode)) {
            return mergePrincipal(basePrincipal, mtlsPrincipal);
        }
        return basePrincipal;
    }

    private AuthPrincipal authenticateHybrid(HttpServletRequest request) {
        AuthPrincipal jwt = authenticateJwt(request);
        if (jwt != null) {
            return jwt;
        }
        return authenticateApiKey(request);
    }

    private AuthPrincipal authenticateApiKey(HttpServletRequest request) {
        String token = extractAuthToken(request);
        List<String> configured = properties.getAuth().getApiKeys();
        if (configured != null && !configured.isEmpty()) {
            if (token == null || token.isBlank()) {
                return null;
            }
            boolean matched = configured.stream().anyMatch(candidate -> candidate.equals(token));
            if (!matched) {
                return null;
            }
        }

        Set<String> roles = parseDelimitedSet(request.getHeader("x-roles"));
        if (roles.isEmpty()) {
            roles = new HashSet<>(Set.of("service"));
        }

        String tenant = request.getHeader("x-tenant-id");
        String agent = request.getHeader("x-agent-id");
        String userId = firstNonBlank(request.getHeader("x-user-id"), "api-key-user");
        String subject = "api-key:" + (token == null || token.isBlank() ? "anonymous" : token.substring(0, Math.min(token.length(), 6)));

        return new AuthPrincipal(
                "api-key",
                subject,
                userId,
                tenant,
                agent,
                roles,
                parseDelimitedSet(request.getHeader("x-allowed-tools")),
                parseDelimitedSet(request.getHeader("x-allowed-skills")),
                parseDelimitedSet(request.getHeader("x-allowed-agents")),
                Map.of()
        );
    }

    private AuthPrincipal authenticateJwt(HttpServletRequest request) {
        String token = extractAuthToken(request);
        if (token == null || !JWT_PATTERN.matcher(token).matches()) {
            return null;
        }

        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return null;
            }

            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            Map<String, Object> payload = objectMapper.readValue(payloadBytes, new TypeReference<>() {
            });

            if (!verifyJwtSignature(parts[0], parts[1], parts[2])) {
                throw new UnauthorizedException("invalid jwt signature");
            }
            validateJwtClaims(payload);

            Set<String> roles = extractRoles(payload);
            if (roles.isEmpty()) {
                roles.add("user");
            }

            Set<String> allowedTools = parseClaimAsSet(payload.get("allowed_tools"));
            allowedTools.addAll(parseClaimAsSet(payload.get("allowedTools")));

            Set<String> allowedSkills = parseClaimAsSet(payload.get("allowed_skills"));
            allowedSkills.addAll(parseClaimAsSet(payload.get("allowedSkills")));

            Set<String> allowedAgents = parseClaimAsSet(payload.get("allowed_agents"));
            allowedAgents.addAll(parseClaimAsSet(payload.get("allowedAgents")));

            for (String scope : parseClaimAsSet(payload.get("scope"))) {
                if (scope.startsWith("tool:")) {
                    allowedTools.add(scope.substring("tool:".length()).trim().toLowerCase(Locale.ROOT));
                } else if (scope.startsWith("skill:")) {
                    allowedSkills.add(scope.substring("skill:".length()).trim().toLowerCase(Locale.ROOT));
                } else if (scope.startsWith("agent:")) {
                    allowedAgents.add(scope.substring("agent:".length()).trim().toLowerCase(Locale.ROOT));
                }
            }

            Map<String, String> attributes = extractStringMap(payload.get("attrs"));
            if (attributes.isEmpty()) {
                attributes = extractStringMap(payload.get("attributes"));
            }

            String subject = firstNonBlank(stringValue(payload.get("sub")), stringValue(payload.get("subject")), "jwt-user");
            String userId = firstNonBlank(stringValue(payload.get("user_id")), stringValue(payload.get("userId")), subject);
            String tenantId = firstNonBlank(stringValue(payload.get("tenant_id")), stringValue(payload.get("tenantId")));
            String agentId = firstNonBlank(stringValue(payload.get("agent_id")), stringValue(payload.get("agentId")));

            return new AuthPrincipal(
                    "jwt",
                    subject,
                    userId,
                    tenantId,
                    agentId,
                    roles,
                    allowedTools,
                    allowedSkills,
                    allowedAgents,
                    attributes
            );
        } catch (UnauthorizedException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new UnauthorizedException("invalid jwt token");
        }
    }

    private AuthPrincipal buildMtlsPrincipal(HttpServletRequest request) {
        GatewayRuntimeProperties.Auth.Mtls mtls = properties.getAuth().getMtls();
        if (!mtls.isEnabled() && !properties.getAuth().isRequireMtls() && !"mtls".equals(normalize(properties.getAuth().getMode()))
                && !"jwt-mtls".equals(normalize(properties.getAuth().getMode()))) {
            return null;
        }

        X509Certificate[] certificates = readClientCertificates(request);
        if (certificates.length == 0) {
            return null;
        }

        X509Certificate leaf = certificates[0];
        String subject = leaf.getSubjectX500Principal().getName();
        String issuer = leaf.getIssuerX500Principal().getName();

        if (!mtls.getTrustedSubjectContains().isEmpty()) {
            boolean trusted = mtls.getTrustedSubjectContains().stream().anyMatch(subject::contains);
            if (!trusted) {
                throw new UnauthorizedException("client certificate subject is not trusted");
            }
        }

        if (!mtls.getTrustedIssuerContains().isEmpty()) {
            boolean trusted = mtls.getTrustedIssuerContains().stream().anyMatch(issuer::contains);
            if (!trusted) {
                throw new UnauthorizedException("client certificate issuer is not trusted");
            }
        }

        Set<String> roles = new HashSet<>(Set.of("mtls"));
        for (Map.Entry<String, String> entry : mtls.getSubjectRoleMappings().entrySet()) {
            if (subject.contains(entry.getKey())) {
                roles.addAll(parseDelimitedSet(entry.getValue()));
            }
        }

        Map<String, String> attrs = new HashMap<>();
        attrs.put("cert.subject", subject);
        attrs.put("cert.issuer", issuer);
        attrs.put("cert.serial", leaf.getSerialNumber().toString(16));

        return new AuthPrincipal(
                "mtls",
                subject,
                firstNonBlank(extractDnField(subject, "CN"), "mtls-user"),
                extractDnField(subject, "O"),
                extractDnField(subject, "OU"),
                roles,
                Set.of(),
                Set.of(),
                Set.of(),
                attrs
        );
    }

    private X509Certificate[] readClientCertificates(HttpServletRequest request) {
        Object certificates = request.getAttribute("jakarta.servlet.request.X509Certificate");
        if (!(certificates instanceof X509Certificate[] certs) || certs.length == 0) {
            certificates = request.getAttribute("javax.servlet.request.X509Certificate");
            if (!(certificates instanceof X509Certificate[] legacyCerts) || legacyCerts.length == 0) {
                return new X509Certificate[0];
            }
            return legacyCerts;
        }
        return certs;
    }

    private AuthPrincipal mergePrincipal(AuthPrincipal tokenPrincipal, AuthPrincipal mtlsPrincipal) {
        Set<String> roles = new HashSet<>(tokenPrincipal.roles());
        roles.addAll(mtlsPrincipal.roles());

        Set<String> tools = new HashSet<>(tokenPrincipal.allowedTools());
        tools.addAll(mtlsPrincipal.allowedTools());

        Set<String> skills = new HashSet<>(tokenPrincipal.allowedSkills());
        skills.addAll(mtlsPrincipal.allowedSkills());

        Set<String> agents = new HashSet<>(tokenPrincipal.allowedAgents());
        agents.addAll(mtlsPrincipal.allowedAgents());

        Map<String, String> attributes = new HashMap<>(tokenPrincipal.attributes());
        attributes.putAll(mtlsPrincipal.attributes());

        return new AuthPrincipal(
                tokenPrincipal.authType() + "+mtls",
                tokenPrincipal.subject(),
                tokenPrincipal.userId(),
                firstNonBlank(tokenPrincipal.tenantId(), mtlsPrincipal.tenantId()),
                firstNonBlank(tokenPrincipal.agentId(), mtlsPrincipal.agentId()),
                roles,
                tools,
                skills,
                agents,
                attributes
        );
    }

    private void enforceRbac(AuthPrincipal principal, List<String> requiredRoles, String requestUri) {
        if (requiredRoles == null || requiredRoles.isEmpty()) {
            return;
        }
        if (!principal.hasAnyRole(requiredRoles)) {
            throw new UnauthorizedException("rbac denied for path: " + requestUri);
        }
    }

    private void enforceAbac(AuthPrincipal principal, HttpServletRequest request) {
        GatewayRuntimeProperties.Auth.Abac abac = properties.getAuth().getAbac();

        if (abac.isEnforceTenantMatch()) {
            String targetTenant = firstNonBlank(
                    request.getHeader("x-tenant-id"),
                    request.getHeader("x-tenant"),
                    request.getParameter("tenantId"),
                    request.getParameter("tenant_id"),
                    request.getParameter("tenant")
            );
            if (targetTenant != null && principal.tenantId() != null && !targetTenant.equalsIgnoreCase(principal.tenantId())) {
                throw new UnauthorizedException("abac denied: tenant mismatch");
            }
        }

        if (abac.isEnforceAgentMatch()) {
            String targetAgent = firstNonBlank(
                    request.getHeader("x-agent-id"),
                    request.getHeader("x-dify-app-id"),
                    request.getParameter("agentId"),
                    request.getParameter("agent_id")
            );
            if (targetAgent != null && principal.agentId() != null && !targetAgent.equalsIgnoreCase(principal.agentId())) {
                throw new UnauthorizedException("abac denied: agent mismatch");
            }
        }

        String uri = normalizePath(request.getRequestURI());
        String toolName = extractToolNameFromPath(uri);
        if (abac.isEnforceToolScope() && toolName != null && !principal.allowedTools().isEmpty()) {
            if (!principal.allowedTools().contains(normalizeToolName(toolName))) {
                throw new UnauthorizedException("abac denied: tool scope not allowed");
            }
        }

        String skillId = extractSkillIdFromPath(uri);
        if (abac.isEnforceSkillScope() && skillId != null && !principal.allowedSkills().isEmpty()) {
            if (!principal.allowedSkills().contains(skillId.toLowerCase(Locale.ROOT))) {
                throw new UnauthorizedException("abac denied: skill scope not allowed");
            }
        }

        if (!principal.allowedAgents().isEmpty() && uri.startsWith("/v1/a2a")) {
            String sourceAgent = firstNonBlank(
                    request.getHeader("x-agent-id"),
                    request.getHeader("x-source-agent-id"),
                    request.getParameter("fromAgentId"),
                    request.getParameter("from_agent_id"),
                    request.getParameter("agentId")
            );
            if (sourceAgent != null && !principal.allowedAgents().contains(sourceAgent.toLowerCase(Locale.ROOT))) {
                throw new UnauthorizedException("abac denied: source agent not allowed");
            }
        }
    }

    private List<String> resolveRequiredRoles(HttpServletRequest request) {
        return resolveRequiredRolesByPath(request.getRequestURI(), request.getMethod());
    }

    private List<String> resolveRequiredRolesByPath(String requestUri, String method) {
        String uri = normalizePath(requestUri);
        String httpMethod = normalizePath(method);
        GatewayRuntimeProperties.Auth.Rbac rbac = properties.getAuth().getRbac();

        if (uri.startsWith("/v1/policy")) {
            return safeList(rbac.getPolicyRoles());
        }
        if (uri.startsWith("/v1/tools/definitions")) {
            return safeList(rbac.getPolicyRoles());
        }
        if (uri.startsWith("/v1/skills") && !uri.contains("/invoke") && !"get".equals(httpMethod)) {
            return safeList(rbac.getPolicyRoles());
        }
        if (uri.startsWith("/v1/audit")) {
            return safeList(rbac.getAuditRoles());
        }
        if (uri.startsWith("/v1/scan") || uri.startsWith("/v1/mcp")) {
            return safeList(rbac.getScanRoles());
        }
        if (uri.startsWith("/v1/platform")) {
            return safeList(rbac.getScanRoles());
        }
        if (uri.startsWith("/v1/control")) {
            return safeList(rbac.getOperatorRoles());
        }
        if (uri.startsWith("/v1/kb")) {
            return safeList(rbac.getOperatorRoles());
        }
        if (uri.startsWith("/v1/a2a")) {
            return safeList(rbac.getA2aInvokeRoles());
        }
        if (uri.contains("/tools/")) {
            return safeList(rbac.getToolInvokeRoles());
        }
        if (uri.contains("/skills/")) {
            return safeList(rbac.getSkillInvokeRoles());
        }
        return safeList(rbac.getModelInvokeRoles());
    }

    private List<String> safeList(List<String> values) {
        if (values == null) {
            return List.of();
        }
        List<String> normalized = new ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isBlank()) {
                normalized.add(trimmed);
            }
        }
        return normalized;
    }

    private void validateJwtClaims(Map<String, Object> claims) {
        long now = Instant.now().getEpochSecond();
        long skew = Math.max(0, properties.getAuth().getJwt().getClockSkewSeconds());

        Long exp = parseLongClaim(claims.get("exp"));
        if (exp != null && now - skew >= exp) {
            throw new UnauthorizedException("jwt token expired");
        }

        Long nbf = parseLongClaim(claims.get("nbf"));
        if (nbf != null && now + skew < nbf) {
            throw new UnauthorizedException("jwt token not active yet");
        }

        String expectedIssuer = normalize(properties.getAuth().getJwt().getIssuer());
        if (!expectedIssuer.isBlank()) {
            String issuer = normalize(stringValue(claims.get("iss")));
            if (!expectedIssuer.equals(issuer)) {
                throw new UnauthorizedException("invalid jwt issuer");
            }
        }

        String expectedAudience = normalize(properties.getAuth().getJwt().getAudience());
        if (!expectedAudience.isBlank()) {
            Set<String> audiences = parseClaimAsSet(claims.get("aud"));
            if (!audiences.contains(expectedAudience)) {
                throw new UnauthorizedException("invalid jwt audience");
            }
        }
    }

    private boolean verifyJwtSignature(String encodedHeader, String encodedPayload, String encodedSignature) {
        try {
            String secret = properties.getAuth().getJwt().getSecret();
            if (secret == null || secret.isBlank()) {
                return false;
            }
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal((encodedHeader + "." + encodedPayload).getBytes(StandardCharsets.UTF_8));
            byte[] actual = Base64.getUrlDecoder().decode(encodedSignature);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception exception) {
            return false;
        }
    }

    private Set<String> extractRoles(Map<String, Object> payload) {
        Set<String> roles = new HashSet<>();
        roles.addAll(parseClaimAsSet(payload.get("roles")));
        roles.addAll(parseClaimAsSet(payload.get("role")));

        for (String scope : parseClaimAsSet(payload.get("scope"))) {
            if (scope.startsWith("role:")) {
                roles.add(scope.substring("role:".length()).trim().toLowerCase(Locale.ROOT));
            }
        }
        return roles;
    }

    private Set<String> parseClaimAsSet(Object value) {
        if (value == null) {
            return new HashSet<>();
        }
        Set<String> result = new HashSet<>();
        if (value instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                if (item != null) {
                    String normalized = item.toString().trim().toLowerCase(Locale.ROOT);
                    if (!normalized.isBlank()) {
                        result.add(normalized);
                    }
                }
            }
            return result;
        }

        String text = value.toString();
        if (text.isBlank()) {
            return result;
        }
        for (String token : text.split("[,\\s]+")) {
            String normalized = token.trim().toLowerCase(Locale.ROOT);
            if (!normalized.isBlank()) {
                result.add(normalized);
            }
        }
        return result;
    }

    private Map<String, String> extractStringMap(Object value) {
        if (!(value instanceof Map<?, ?> map) || map.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new HashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                result.put(entry.getKey().toString(), entry.getValue().toString());
            }
        }
        return result;
    }

    private Long parseLongClaim(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (Exception exception) {
            return null;
        }
    }

    private Set<String> parseDelimitedSet(String value) {
        if (value == null || value.isBlank()) {
            return new HashSet<>();
        }
        Set<String> result = new HashSet<>();
        for (String part : value.split("[,\\s]+")) {
            String normalized = part.trim().toLowerCase(Locale.ROOT);
            if (!normalized.isBlank()) {
                result.add(normalized);
            }
        }
        return result;
    }

    private String extractAuthToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && !authorization.isBlank()) {
            if (authorization.startsWith("Bearer ")) {
                return authorization.substring(7).trim();
            }
            return authorization.trim();
        }

        String apiKeyHeader = request.getHeader("x-api-key");
        if (apiKeyHeader != null && !apiKeyHeader.isBlank()) {
            return apiKeyHeader.trim();
        }
        return null;
    }

    private String extractDnField(String dn, String field) {
        if (dn == null || dn.isBlank() || field == null || field.isBlank()) {
            return null;
        }
        String pattern = field.trim() + "=([^,]+)";
        Matcher matcher = Pattern.compile(pattern).matcher(dn);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1).trim();
    }

    private String extractToolNameFromPath(String uri) {
        if (uri == null) {
            return null;
        }
        int index = uri.indexOf("/tools/");
        if (index < 0) {
            return null;
        }
        String remaining = uri.substring(index + "/tools/".length());
        if (remaining.isBlank()) {
            return null;
        }
        int slashIndex = remaining.indexOf('/');
        String tool = slashIndex >= 0 ? remaining.substring(0, slashIndex) : remaining;
        return tool.isBlank() ? null : tool;
    }

    private String extractSkillIdFromPath(String uri) {
        if (uri == null) {
            return null;
        }
        int index = uri.indexOf("/skills/");
        if (index < 0) {
            return null;
        }
        String remaining = uri.substring(index + "/skills/".length());
        if (remaining.isBlank()) {
            return null;
        }
        int slashIndex = remaining.indexOf('/');
        String skillId = slashIndex >= 0 ? remaining.substring(0, slashIndex) : remaining;
        return skillId.isBlank() ? null : skillId;
    }

    private String normalizeToolName(String toolName) {
        if (toolName == null || toolName.isBlank()) {
            return "";
        }
        String normalized = toolName.trim().toLowerCase(Locale.ROOT);
        normalized = normalized.replace('_', '.').replace('-', '.');
        return normalized;
    }

    private String normalizePath(String path) {
        if (path == null) {
            return "";
        }
        return path.trim().toLowerCase(Locale.ROOT);
    }

    private String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString();
        return text.isBlank() ? null : text;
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

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
