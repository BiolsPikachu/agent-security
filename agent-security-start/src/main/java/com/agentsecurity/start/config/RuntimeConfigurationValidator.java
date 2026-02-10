package com.agentsecurity.start.config;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class RuntimeConfigurationValidator {

    private static final Logger LOGGER = LoggerFactory.getLogger(RuntimeConfigurationValidator.class);
    private static final String DEFAULT_API_KEY = "change-me-for-production";
    private static final String DEFAULT_JWT_SECRET = "change-me-jwt-secret";
    private static final String DEFAULT_A2A_SECRET = "change-me-a2a-secret";

    private final GatewayRuntimeProperties properties;

    public RuntimeConfigurationValidator(GatewayRuntimeProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void validate() {
        List<String> violations = new ArrayList<>();
        if (!properties.getAuth().isEnabled()) {
            violations.add("auth.enabled=false");
        }

        if (containsDefaultApiKey()) {
            violations.add("auth.api-keys contains default key");
        }

        String authMode = normalize(properties.getAuth().getMode());
        if (usesJwt(authMode) && DEFAULT_JWT_SECRET.equals(properties.getAuth().getJwt().getSecret())) {
            violations.add("auth.jwt.secret uses default value");
        }

        if (properties.getA2a().isSignatureEnabled() && DEFAULT_A2A_SECRET.equals(properties.getA2a().getHmacSecret())) {
            violations.add("a2a.hmac-secret uses default value");
        }

        String modelType = normalize(properties.getProvider().getModel().getType());
        if (usesOpenAiCompatibleModel(modelType)
                && (properties.getProvider().getModel().getApiKey() == null
                || properties.getProvider().getModel().getApiKey().isBlank())) {
            violations.add("provider.model.api-key is empty for openai-compatible mode");
        }

        if (violations.isEmpty()) {
            return;
        }

        String details = String.join("; ", violations);
        if (properties.getHardening().isWarnOnDefaultSecrets()) {
            LOGGER.warn("Detected weak runtime security configuration: {}", details);
        }
        if (properties.getHardening().isFailFastOnDefaultSecrets()) {
            throw new IllegalStateException("Startup blocked by weak runtime security configuration: " + details);
        }
    }

    private boolean containsDefaultApiKey() {
        if (properties.getAuth().getApiKeys() == null || properties.getAuth().getApiKeys().isEmpty()) {
            return false;
        }
        return properties.getAuth().getApiKeys().stream().anyMatch(DEFAULT_API_KEY::equals);
    }

    private boolean usesJwt(String mode) {
        return "jwt".equals(mode) || "jwt-mtls".equals(mode) || "hybrid".equals(mode);
    }

    private boolean usesOpenAiCompatibleModel(String modelType) {
        return "openai-compatible".equals(modelType) || "openai".equals(modelType);
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
