package com.agentsecurity.storage.api;

import com.agentsecurity.common.skill.SkillDefinition;

import java.util.Collection;
import java.util.Optional;

public interface SkillDefinitionStore {

    void upsert(SkillDefinition definition);

    Optional<SkillDefinition> findBySkillId(String skillId);

    Collection<SkillDefinition> findAll();

    boolean delete(String skillId);
}
