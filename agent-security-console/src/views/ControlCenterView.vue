<template>
  <div class="control-center-view">
    <GlowCard title="控制中心导航">
      <p class="mini-note">
        已按资产类型拆分为独立页面，分别处理平台接入、智能体资产、MCP 扫描任务与总览指标。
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
  { to: '/control/overview', label: '控制总览' },
  { to: '/control/platforms', label: '平台接入' },
  { to: '/control/agents', label: '智能体资产' },
  { to: '/control/mcp', label: 'MCP任务' }
];

function isActive(path) {
  return route.path === path;
}
</script>
