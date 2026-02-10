# Agent Security Console（Vue 3）

这是一个与后端网关强绑定的前端控制台，目标是把你当前项目里的能力全部可视化并可操作：
1. 控制中心（平台接入、Agent 资产、MCP 任务）
2. 扫描中心（离线扫描、平台静态/动态扫描、MCP 扫描、加固建议）
3. 运行演练台（OpenAI/Tool/Skill/A2A/KB/Chain）
4. 治理与审计（审计回放、策略规则、Tool/Skill 定义）

## 1. 目录结构

```text
agent-security-console/
├── index.html
├── package.json
├── vite.config.js
└── src
    ├── api
    │   ├── http.js
    │   ├── control.js
    │   ├── scan.js
    │   ├── runtime.js
    │   └── governance.js
    ├── assets/main.css
    ├── components
    │   ├── AppShell.vue
    │   ├── GlowCard.vue
    │   ├── JsonEditor.vue
    │   └── ResponsePanel.vue
    ├── router/index.js
    ├── state/workspace.js
    ├── views
    │   ├── DashboardView.vue
    │   ├── ControlCenterView.vue
    │   ├── ScanCenterView.vue
    │   ├── RuntimeLabView.vue
    │   └── GovernanceView.vue
    ├── App.vue
    └── main.js
```

## 2. 启动方式

前置条件：
1. Node.js 20+
2. 后端 `agent-security-start` 已启动（默认 `http://localhost:8087`）

安装并启动：

```bash
cd agent-security-console
npm install
npm run dev
```

默认地址：`http://localhost:5173`

构建：

```bash
npm run build
npm run preview
```

## 3. 连接后端

页面左上角「连接设置」里配置：
1. `Base URL`：默认 `http://localhost:8087`
2. `Token`：默认示例是 `change-me-for-production`（若粘贴了 `Bearer xxx` 也会自动规范化）
3. `Tenant / Agent / Session / User / Caller Role`

说明：
1. 浏览器访问前端时，优先使用 `localhost` 访问后端；`host.docker.internal` 主要用于容器访问宿主机。
2. 前端会自动把 `Caller Role` 写入请求头 `x-roles`。访问控制面接口（`/v1/control/*`）时，建议使用 `admin` / `security` / `ops`。

这些值会自动写入浏览器 `localStorage`，刷新后保留。

## 4. 页面说明

### 4.1 态势总览

接口：
1. `GET /v1/control/overview`
2. `GET /v1/scan/reports`
3. `GET /v1/platform/plugins`
4. `GET /v1/platform/adapters`
5. `GET /v1/scan/a2a/graph`
6. `POST /v1/scan/run`（快速扫描）

### 4.2 控制中心

接口：
1. 平台连接：`/v1/control/platform-connections*`
2. Agent 资产：`/v1/control/agents*`
3. MCP 任务：`/v1/control/mcp/tasks*`、`/v1/control/mcp/runs`

能力：创建、更新、删除、同步、手动执行、历史查询。

### 4.3 扫描中心

接口：
1. 离线扫描：`/v1/scan/run`、`/v1/scan/reports*`、`/v1/scan/a2a/graph`
2. 平台扫描：`/v1/platform/scan/static`、`/v1/platform/scan/dynamic`
3. 插件扫描：`/v1/platform/scan/{pluginId}`
4. MCP 扫描：`/v1/mcp/scan/schema`、`/v1/mcp/scan/runtime`
5. 加固建议：`/v1/platform/remediation/suggest`

### 4.4 运行演练台

接口：
1. 模型：`POST /v1/chat/completions`
2. Tool：`POST /v1/tools/{toolName}/invoke`
3. Skill：`POST /v1/skills/{skillId}/invoke`
4. A2A：`POST /v1/a2a/sign`、`POST /v1/a2a/messages`
5. KB：`POST /v1/kb/chunks/ingest`、`POST /v1/kb/chunks/retrieve`、`POST /v1/kb/chunks/{chunkId}/quarantine`、`GET /v1/kb/chunks`
6. 链路：`POST /v1/chain/run`
7. Dify 兼容：`POST /integration/dify/tools/{toolName}`、`POST /integration/dify/skills/{skillId}/invoke`

说明：所有调用会显示 `x-trace-id` 和 `x-policy-action`（如果后端返回）。

### 4.5 治理与审计

接口：
1. 审计：`GET /v1/audit/{traceId}`、`POST /v1/audit/{traceId}/replay`
2. 策略：`GET /v1/policy/rules`、`POST /v1/policy/rules/keyword-block`、`POST /v1/policy/rules/regex-mask`、`DELETE /v1/policy/rules/{ruleName}`
3. Tool 定义：`GET/POST /v1/tools/definitions`
4. Skill 定义：`GET/POST /v1/skills`、`DELETE /v1/skills/{skillId}`

## 5. 常见问题

1. 401/403：检查 Token、JWT、RBAC/ABAC 配置。
2. 页面显示请求成功但业务被拦截：看响应头 `x-policy-action` 和 `x-policy-reason`。
3. 请求超时：检查后端并发限流与超时阈值（网关配置）。
4. 本地联调跨域：已通过 `vite.config.js` 配置代理，前端统一请求同源 `/v1/*`。

## 6. 生产建议

1. 前端与后端统一由反向代理托管（Nginx / Gateway）。
2. Token 不写死，接入企业 SSO 后用短期 JWT。
3. 高危动作（删除、执行扫描任务）在前端再增加二次确认弹窗。
4. 对报表页面增加导出与检索（可接 Doris/Neo4j 结果接口）。
