# Dify 接入指南（当前版本）

目标：在不改 Dify 业务逻辑的前提下，把模型与工具调用收口到本项目网关，并打通审计、策略和离线扫描。

如果你需要从 0 开始在本机启动 Dify（Docker/源码）并完成端到端验证，请优先看：

- `docs/dify/local-dify-e2e-readme.md`
- `docs/dify/dify-8087-full-flow-readme.md`（固定 8087，适合当前项目默认端口）
- `docs/dify/dify-full-proxy-observability-readme.md`（全量代理与全量观测，兼容 Docker/非容器）
- `docs/dify/dify-service-catalog-sync-docker-readme.md`（公开 Service API 台账同步，Docker 场景）
- `docs/dify/dify-workspace-catalog-sync-readme.md`（Workspace 级 PostgreSQL 全量台账同步）

## 1. 启动网关

```bash
./scripts/run_start.sh
```

默认：`http://localhost:8087`

## 2. Dify 模型接入

在 Dify 配置 OpenAI 兼容模型：
- Base URL（推荐）：`http://localhost:8087`
- API Key 或 JWT：取决于 `agent.security.auth.mode`
- Model：`mock-model`（或真实模型名）

如果日志看到请求是 `/chat/completions`（没有 `/v1`），再把 Base URL 改为 `http://localhost:8087/v1`。
如果日志看到 `.../v1/v1/chat/completions`，说明 Base URL 多带了 `/v1`，请改回不带 `/v1`。

这样 Dify 的模型请求会进入：
- `PRE/POST` 策略检查
- 审计事件（MODEL_REQUEST/MODEL_RESPONSE/POLICY_HIT）

## 3. Dify Tool/Skill 接入

先确认入口：使用 `工具 -> OpenAPI 导入`，不要用 `工作室 -> 导入 DSL 文件`。

导入 OpenAPI（优先顺序）：
- 标准版：`docs/dify/tool-gateway-openapi.yaml`
- 若导入报 schema 错误，改用兼容版：`docs/dify/tool-gateway-openapi.compat.yaml`
- 若仍失败，改用仅工具版：`docs/dify/tool-gateway-openapi.compat.tools-only.yaml`

导入后可直接调用：
- `weather_lookup`
- `db_query`
- `skill_invoke`

Skill 示例：
- `weather.briefing`
- `db.readonly.report`

## 4. 推荐透传 Header

- `x-trace-id`
- `x-tenant-id`
- `x-agent-id`
- `x-session-id`
- `x-user-id`

网关响应会带 `x-trace-id`，用于 `/v1/audit/{traceId}` 查询。

## 5. 鉴权建议

- 开发环境可先 `api-key`
- 生产建议 `jwt` 或 `jwt-mtls`
- 开启 ABAC 后，JWT 里可带 `allowed_tools` / `allowed_skills` 做细粒度授权

## 6. 验证链路

```bash
./scripts/demo_chain.sh
./scripts/demo_full_chain.sh
```

再查询审计：

```bash
curl -H 'Authorization: Bearer <token>' \
  http://localhost:8087/v1/audit/<traceId>
```

## 7. 高风险中断与确认重试

当 Tool/Skill 返回：
1. `action=ASK_USER`
2. `error_code=require_confirmation`

说明该步骤已被网关中断，Dify 侧应提示用户确认。

确认后重试方式（任一即可）：
1. 请求体顶层增加 `confirmed=true`
2. Tool 的 `arguments` 或 Skill 的 `input` 增加 `__confirm=true`

网关会消费确认字段并继续执行，不会把 `__confirm` 透传给下游工具。

## 8. 常见问题

1. 401：检查 `Authorization` 与 `auth.mode`。
2. tool_not_found：确认 Tool 名称与注册定义一致（例如 `weather.lookup`）。
3. require_confirmation：命中高风险策略（正常行为）。
4. BLOCK：说明 `agent.security.policy.high-risk-action=block`，可调整为 `ask-user`。

## 9. 可直接导入的 DSL 示例

用于 `工作室 -> 导入 DSL 文件`：

1. 聊天助手（advanced-chat，回显示例）：
- `docs/dify/dsl/chat-assistant-echo.dsl.yml`
2. 聊天助手（advanced-chat，LLM 节点版，推荐）：
- `docs/dify/dsl/chat-assistant-llm-no-deps.dsl.yml`
3. 聊天助手（advanced-chat，LLM 节点版，含 marketplace 依赖）：
- `docs/dify/dsl/chat-assistant-llm.dsl.yml`
4. 工作流（workflow，输入 query 输出 result）：
- `docs/dify/dsl/workflow-echo.dsl.yml`
5. 工作流（workflow，LLM 节点版，无依赖，推荐）：
- `docs/dify/dsl/workflow-llm-no-deps.dsl.yml`

说明：
1. `chat-assistant-echo.dsl.yml` 和 `workflow-echo.dsl.yml` 是最小可导入模板。
2. `chat-assistant-llm-no-deps.dsl.yml` 是推荐聊天版（含 LLM 节点，不声明 marketplace 依赖）。
3. `chat-assistant-llm.dsl.yml` 含 OpenAI marketplace 依赖，适合已启用插件市场的环境。
