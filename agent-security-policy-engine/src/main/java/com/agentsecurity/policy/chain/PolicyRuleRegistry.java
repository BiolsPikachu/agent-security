package com.agentsecurity.policy.chain;

import com.agentsecurity.policy.rule.PolicyRule;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

public class PolicyRuleRegistry {

    private final CopyOnWriteArrayList<PolicyRule> rules = new CopyOnWriteArrayList<>();

    public void register(PolicyRule rule) {
        removeByName(rule.name());
        rules.add(rule);
    }

    public void unregister(PolicyRule rule) {
        rules.remove(rule);
    }

    public boolean removeByName(String name) {
        return rules.removeIf(rule -> rule.name().equals(name));
    }

    public Optional<PolicyRule> findByName(String name) {
        return rules.stream().filter(rule -> rule.name().equals(name)).findFirst();
    }

    public List<PolicyRule> snapshot() {
        return rules.stream()
                .sorted(Comparator.comparingInt(PolicyRule::priority))
                .toList();
    }
}
