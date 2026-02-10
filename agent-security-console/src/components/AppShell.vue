<template>
  <div class="app-shell">
    <aside class="side-nav">
      <div class="brand">
        <div class="brand-orb" />
        <div>
          <p class="brand-title">Aegis Console</p>
          <p class="brand-subtitle">Agent Security Command</p>
        </div>
      </div>

      <div class="side-nav-scroll">
        <nav class="nav-list">
          <div v-for="group in menuGroups" :key="group.title" class="nav-group">
            <p class="nav-group-title">{{ group.title }}</p>
            <RouterLink
              v-for="item in group.items"
              :key="item.to"
              :to="item.to"
              class="nav-item"
              active-class="nav-item--active"
            >
              <span class="nav-icon">{{ item.icon }}</span>
              <span>{{ item.label }}</span>
            </RouterLink>
          </div>
        </nav>
      </div>

      <div class="nav-footnote">
        <p>Runtime Guard + Control Plane</p>
        <p>Traceable and Policy-Driven</p>
      </div>
    </aside>

    <main class="main-stage">
      <header class="topbar">
        <div>
          <h1 class="page-title">{{ route.meta?.title || '控制台' }}</h1>
          <p class="page-subtitle">统一接入、统一防护、统一审计</p>
        </div>

        <div class="topbar-right">
          <span class="context-pill">{{ workspace.tenantId }}</span>
          <span class="context-pill">{{ workspace.agentId }}</span>
          <button class="ghost-btn" type="button" @click="showSettings = !showSettings">
            {{ showSettings ? '收起连接设置' : '展开连接设置' }}
          </button>
        </div>
      </header>

      <section v-if="!showSettings" class="workspace-summary">
        <div>
          <strong>当前连接</strong>
          <code>{{ workspace.baseUrl }}</code>
        </div>
        <button class="secondary-btn" type="button" @click="showSettings = true">编辑连接参数</button>
      </section>

      <section v-if="showSettings" class="workspace-panel">
        <div class="workspace-grid">
          <label>
            <span>Base URL</span>
            <input v-model="workspace.baseUrl" type="text" placeholder="http://localhost:8087" />
          </label>
          <label>
            <span>Token</span>
            <input v-model="workspace.token" type="password" placeholder="API key (e.g. change-me-for-production)" />
          </label>
          <label>
            <span>Tenant</span>
            <input v-model="workspace.tenantId" type="text" />
          </label>
          <label>
            <span>Agent</span>
            <input v-model="workspace.agentId" type="text" />
          </label>
          <label>
            <span>Session</span>
            <input v-model="workspace.sessionId" type="text" />
          </label>
          <label>
            <span>User</span>
            <input v-model="workspace.userId" type="text" />
          </label>
          <label>
            <span>Caller Role</span>
            <input v-model="workspace.callerRole" type="text" />
          </label>
        </div>
        <div class="workspace-actions">
          <button class="primary-btn" type="button" @click="persistWorkspace">保存</button>
          <button class="danger-btn" type="button" @click="handleReset">重置默认</button>
        </div>
      </section>

      <section class="page-content">
        <RouterView />
      </section>
    </main>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue';
import { useRoute, RouterLink, RouterView } from 'vue-router';
import { workspace, persistWorkspace, resetWorkspace } from '../state/workspace';

const route = useRoute();
const showSettings = ref(false);

const menuGroups = [
  {
    title: '控制平面',
    items: [
      { to: '/control/overview', label: '控制总览', icon: '◎' },
      { to: '/control/platforms', label: '平台接入', icon: '◔' },
      { to: '/control/agents', label: '智能体资产', icon: '◕' },
      { to: '/control/mcp', label: 'MCP任务', icon: '◑' }
    ]
  },
  {
    title: '运行与治理',
    items: [
      { to: '/', label: '态势总览', icon: '◉' },
      { to: '/scan', label: '扫描中心', icon: '◌' },
      { to: '/runtime', label: '运行演练台', icon: '◍' },
      { to: '/governance', label: '治理与审计', icon: '◈' }
    ]
  }
];

watch(workspace, () => {
  persistWorkspace();
}, { deep: true });

function handleReset() {
  resetWorkspace();
}
</script>
