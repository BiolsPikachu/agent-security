package com.agentsecurity.storage.memory;

import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.storage.api.SkillDefinitionStore;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemorySkillDefinitionStore implements SkillDefinitionStore {

    private final Map<String, SkillDefinition> skillDefinitions = new ConcurrentHashMap<>();

    @Override
    public void upsert(SkillDefinition definition) {
        skillDefinitions.put(definition.skillId(), definition);
    }

    @Override
    public Optional<SkillDefinition> findBySkillId(String skillId) {
        return Optional.ofNullable(skillDefinitions.get(skillId));
    }

    @Override
    public Collection<SkillDefinition> findAll() {
        return skillDefinitions.values();
    }

    @Override
    public boolean delete(String skillId) {
        return skillDefinitions.remove(skillId) != null;
    }
}
