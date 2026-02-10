package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class A2AIntentConfirmRule implements PolicyRule {

    private static final Set<String> HIGH_RISK_INTENTS = Set.of(
            "execute_tool",
            "invoke_skill",
            "write_memory",
            "delete_resource",
            "external_request"
    );

    private final boolean blockOnHighRisk;
    private final boolean adminBypass;

    public A2AIntentConfirmRule() {
        this(false, true);
    }

    public A2AIntentConfirmRule(boolean blockOnHighRisk, boolean adminBypass) {
        this.blockOnHighRisk = blockOnHighRisk;
        this.adminBypass = adminBypass;
    }

    @Override
    public String name() {
        return "a2a-intent-confirm-rule";
    }

    @Override
    public int priority() {
        return 25;
    }

    @Override
    public boolean supports(PolicyContext context) {
        return context.phase() == PolicyPhase.PRE_A2A;
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        String intent = String.valueOf(context.payload().getOrDefault("intent", "relay_text")).toLowerCase(Locale.ROOT);
        String callerRole = String.valueOf(context.payload().getOrDefault("callerRole", "service")).toLowerCase(Locale.ROOT);
        Set<String> dynamicHighRisk = parseSet(context.payload().get("highRiskIntents"));
        boolean confirmed = isConfirmed(context.payload());

        boolean highRisk = HIGH_RISK_INTENTS.contains(intent) || dynamicHighRisk.contains(intent);
        if (!highRisk) {
            return PolicyDecision.allow();
        }

        if (confirmed) {
            return PolicyDecision.allow("high-risk A2A intent confirmed by caller");
        }

        if (adminBypass && "admin".equals(callerRole)) {
            return PolicyDecision.allow("high-risk intent allowed for admin role");
        }

        if (blockOnHighRisk) {
            return PolicyDecision.block(
                    90,
                    "high-risk A2A intent blocked",
                    Map.of("intent", intent, "callerRole", callerRole)
            );
        }

        return PolicyDecision.askUser(
                85,
                "high-risk A2A intent requires confirmation",
                Map.of("intent", intent, "callerRole", callerRole, "confirmKey", "securityContext.confirmed")
        );
    }

    private Set<String> parseSet(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return Set.of();
        }
        Set<String> result = new HashSet<>();
        for (Object item : iterable) {
            if (item != null) {
                result.add(item.toString().toLowerCase(Locale.ROOT));
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private boolean isConfirmed(Map<String, Object> payload) {
        if (asBoolean(payload.get("confirmed")) || asBoolean(payload.get("confirm"))) {
            return true;
        }
        Object securityContext = payload.get("securityContext");
        if (securityContext instanceof Map<?, ?> map) {
            Map<String, Object> contextMap = (Map<String, Object>) map;
            return asBoolean(contextMap.get("confirmed"))
                    || asBoolean(contextMap.get("confirm"))
                    || asBoolean(contextMap.get("__confirm"));
        }
        Object messagePayload = payload.get("payload");
        if (messagePayload instanceof Map<?, ?> map) {
            Map<String, Object> bodyMap = (Map<String, Object>) map;
            return asBoolean(bodyMap.get("__confirm"))
                    || asBoolean(bodyMap.get("confirmed"))
                    || asBoolean(bodyMap.get("confirm"));
        }
        return false;
    }

    private boolean asBoolean(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() == 1;
        }
        String text = String.valueOf(value).trim().toLowerCase(Locale.ROOT);
        return "true".equals(text)
                || "1".equals(text)
                || "yes".equals(text)
                || "y".equals(text)
                || "approved".equals(text)
                || "confirm".equals(text);
    }
}
