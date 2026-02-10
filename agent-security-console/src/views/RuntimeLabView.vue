<template>
  <div class="runtime-lab-view">
    <GlowCard title="运行演练台导航">
      <p class="mini-note">
        运行联调能力已拆分为独立页面，可按链路阶段单独测试模型、Tool、A2A、KB、链路与 Dify 兼容接口。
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
  { to: '/runtime/model', label: '模型调用' },
  { to: '/runtime/tool-skill', label: 'Tool / Skill' },
  { to: '/runtime/a2a', label: 'A2A 网关' },
  { to: '/runtime/kb', label: '知识库安全' },
  { to: '/runtime/chain', label: '链路联调' },
  { to: '/runtime/dify', label: 'Dify 兼容' }
];

function isActive(path) {
  return route.path === path;
}
</script>
