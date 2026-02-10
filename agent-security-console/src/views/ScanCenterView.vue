<template>
  <div class="scan-center-view">
    <GlowCard title="扫描中心导航">
      <p class="mini-note">
        扫描能力已拆分为独立页面，分别处理离线扫描、平台扫描、MCP 扫描与加固建议。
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
  { to: '/scan/offline', label: '离线扫描' },
  { to: '/scan/platform', label: '平台扫描' },
  { to: '/scan/mcp', label: 'MCP 扫描' },
  { to: '/scan/remediation', label: '加固建议' }
];

function isActive(path) {
  return route.path === path;
}
</script>
