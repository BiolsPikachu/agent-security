import { createRouter, createWebHistory } from 'vue-router';
import DashboardView from '../views/DashboardView.vue';
import ControlCenterView from '../views/ControlCenterView.vue';
import ControlOverviewView from '../views/control/ControlOverviewView.vue';
import ControlPlatformsView from '../views/control/ControlPlatformsView.vue';
import ControlAgentsView from '../views/control/ControlAgentsView.vue';
import ControlMcpTasksView from '../views/control/ControlMcpTasksView.vue';
import ScanCenterView from '../views/ScanCenterView.vue';
import ScanOfflineView from '../views/scan/ScanOfflineView.vue';
import ScanPlatformView from '../views/scan/ScanPlatformView.vue';
import ScanMcpView from '../views/scan/ScanMcpView.vue';
import ScanRemediationView from '../views/scan/ScanRemediationView.vue';
import RuntimeLabView from '../views/RuntimeLabView.vue';
import RuntimeModelView from '../views/runtime/RuntimeModelView.vue';
import RuntimeToolSkillView from '../views/runtime/RuntimeToolSkillView.vue';
import RuntimeA2AView from '../views/runtime/RuntimeA2AView.vue';
import RuntimeKbView from '../views/runtime/RuntimeKbView.vue';
import RuntimeChainView from '../views/runtime/RuntimeChainView.vue';
import RuntimeDifyView from '../views/runtime/RuntimeDifyView.vue';
import GovernanceView from '../views/GovernanceView.vue';
import GovernanceAuditView from '../views/governance/GovernanceAuditView.vue';
import GovernancePolicyView from '../views/governance/GovernancePolicyView.vue';
import GovernanceDefinitionsView from '../views/governance/GovernanceDefinitionsView.vue';

const routes = [
  { path: '/', name: 'dashboard', component: DashboardView, meta: { title: '态势总览' } },
  {
    path: '/control',
    component: ControlCenterView,
    meta: { title: '控制中心' },
    children: [
      { path: '', redirect: '/control/overview' },
      { path: 'overview', name: 'control-overview', component: ControlOverviewView, meta: { title: '控制中心 / 总览' } },
      { path: 'platforms', name: 'control-platforms', component: ControlPlatformsView, meta: { title: '控制中心 / 平台接入' } },
      { path: 'agents', name: 'control-agents', component: ControlAgentsView, meta: { title: '控制中心 / 智能体资产' } },
      { path: 'mcp', name: 'control-mcp', component: ControlMcpTasksView, meta: { title: '控制中心 / MCP任务' } }
    ]
  },
  {
    path: '/scan',
    component: ScanCenterView,
    meta: { title: '扫描中心' },
    children: [
      { path: '', redirect: '/scan/offline' },
      { path: 'offline', name: 'scan-offline', component: ScanOfflineView, meta: { title: '扫描中心 / 离线扫描' } },
      { path: 'platform', name: 'scan-platform', component: ScanPlatformView, meta: { title: '扫描中心 / 平台扫描' } },
      { path: 'mcp', name: 'scan-mcp', component: ScanMcpView, meta: { title: '扫描中心 / MCP 扫描' } },
      { path: 'remediation', name: 'scan-remediation', component: ScanRemediationView, meta: { title: '扫描中心 / 加固建议' } }
    ]
  },
  {
    path: '/runtime',
    component: RuntimeLabView,
    meta: { title: '运行演练台' },
    children: [
      { path: '', redirect: '/runtime/model' },
      { path: 'model', name: 'runtime-model', component: RuntimeModelView, meta: { title: '运行演练台 / 模型调用' } },
      { path: 'tool-skill', name: 'runtime-tool-skill', component: RuntimeToolSkillView, meta: { title: '运行演练台 / Tool 与 Skill' } },
      { path: 'a2a', name: 'runtime-a2a', component: RuntimeA2AView, meta: { title: '运行演练台 / A2A 网关' } },
      { path: 'kb', name: 'runtime-kb', component: RuntimeKbView, meta: { title: '运行演练台 / 知识库安全' } },
      { path: 'chain', name: 'runtime-chain', component: RuntimeChainView, meta: { title: '运行演练台 / 链路联调' } },
      { path: 'dify', name: 'runtime-dify', component: RuntimeDifyView, meta: { title: '运行演练台 / Dify 兼容' } }
    ]
  },
  {
    path: '/governance',
    component: GovernanceView,
    meta: { title: '治理与审计' },
    children: [
      { path: '', redirect: '/governance/audit' },
      { path: 'audit', name: 'governance-audit', component: GovernanceAuditView, meta: { title: '治理与审计 / 审计回放' } },
      { path: 'policy', name: 'governance-policy', component: GovernancePolicyView, meta: { title: '治理与审计 / 策略规则' } },
      { path: 'definitions', name: 'governance-definitions', component: GovernanceDefinitionsView, meta: { title: '治理与审计 / Tool 与 Skill 定义' } }
    ]
  }
];

const router = createRouter({
  history: createWebHistory(),
  routes
});

router.afterEach((to) => {
  document.title = `${to.meta?.title || '控制台'} - Agent Security Console`;
});

export default router;
