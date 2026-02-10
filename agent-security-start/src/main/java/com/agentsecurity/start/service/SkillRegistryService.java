package com.agentsecurity.start.service;

import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.storage.api.SkillDefinitionStore;

import java.util.Collection;
import java.util.Optional;

public class SkillRegistryService {

    private final SkillDefinitionStore skillDefinitionStore;

    public SkillRegistryService(SkillDefinitionStore skillDefinitionStore) {
        this.skillDefinitionStore = skillDefinitionStore;
    }

    public void upsert(SkillDefinition skillDefinition) {
        skillDefinitionStore.upsert(skillDefinition);
    }

    public Optional<SkillDefinition> resolve(String skillId) {
        return skillDefinitionStore.findBySkillId(skillId);
    }

    public Collection<SkillDefinition> listAll() {
        return skillDefinitionStore.findAll();
    }

    public boolean delete(String skillId) {
        return skillDefinitionStore.delete(skillId);
    }
}
