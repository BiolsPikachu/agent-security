<template>
  <div class="governance-view">
    <GlowCard title="治理与审计导航">
      <p class="mini-note">
        治理能力已拆分为独立页面，按审计回放、策略规则、Tool/Skill 定义分别管理。
      </p>
      <div class="tabs tabs--spaced">
        <RouterLink
          v-for="item in tabs"
          :key="item.to"
          :to="item.to"
          class="tab-btn control-tab-link"
          :class="{ 'tab-btn--active': isActive(item.to) }"
        >
          {{ item.label }}
        </RouterLink>
      </div>
    </GlowCard>

    <RouterView />
  </div>
</template>

<script setup>
import { useRoute, RouterLink, RouterView } from 'vue-router';
import GlowCard from '../components/GlowCard.vue';

const route = useRoute();

const tabs = [
  { to: '/governance/audit', label: '审计与回放' },
  { to: '/governance/policy', label: '策略规则' },
  { to: '/governance/definitions', label: 'Tool / Skill 定义' }
];

function isActive(path) {
  return route.path === path;
}
</script>
