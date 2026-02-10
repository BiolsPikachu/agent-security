# 其他平台接入指南（Dify 之外的通用接入）

目标：让任何第三方智能体平台（LangChain、LangGraph、自研 Agent、OpenAI-Compatible 框架）在最小改造下接入本平台，并具备运行时防护、静态扫描、动态扫描、MCP 扫描和加固闭环能力。

配套图示文档：`docs/architecture-and-integration-diagrams.md`

## 1. 接入总原则

必须收口的边界：
1. 模型调用
2. Tool 调用
3. Skill 调用
4. A2A 消息
5. MCP 扫描调用

只要把这 5 类调用统一走网关，安全能力就天然生效。

## 2. 必接 API（跨平台统一）

运行时：
1. `POST /v1/chat/completions`
2. `POST /v1/tools/{toolName}/invoke`
3. `POST /v1/skills/{skillId}/invoke`
4. `POST /v1/a2a/sign`
5. `POST /v1/a2a/messages`

扫描与加固：
1. `POST /v1/mcp/scan/schema`
2. `POST /v1/mcp/scan/runtime`
3. `POST /v1/platform/scan/static`
4. `POST /v1/platform/scan/dynamic`
5. `POST /v1/platform/remediation/suggest`
6. `POST /v1/scan/run`
7. `GET /v1/scan/reports`
8. `GET /v1/scan/a2a/graph`

## 3. 鉴权与租户隔离

支持模式：
1. API Key
2. JWT
3. mTLS
4. JWT+mTLS
5. hybrid（JWT 优先，回退 API Key）

生产建议：
1. 外部平台到网关：`jwt-mtls`
2. 内部服务到网关：`jwt` + 短期 token
3. 打开 ABAC：`tenant/tool/skill/agent` scope

关键 RBAC 路径映射：
1. `/v1/platform/**`、`/v1/scan/**`、`/v1/mcp/**` 需要 `scanRoles`
2. `/v1/a2a/**` 需要 `a2aInvokeRoles`
3. `/v1/tools/**`、`/v1/skills/**` 分别需要 tool/skill invoke roles

## 4. 上下文透传规范

推荐透传 Header：
1. `x-trace-id`
2. `x-tenant-id`
3. `x-agent-id`
4. `x-session-id`
5. `x-user-id`

返回 Header：
1. `x-trace-id`（用于审计追踪）
2. `x-policy-action`（ALLOW/MASK/BLOCK/ASK_USER/DEFER）
3. `x-policy-reason`（命中原因，非空时返回）

建议每次调用都透传 `x-trace-id`，否则由网关自动生成。

## 5. 三方平台接入步骤

## 5.1 LangChain / LangGraph

1. 将模型 client base URL 指向网关 `/v1`。
2. 将工具执行器改为调用 `/v1/tools/{toolName}/invoke`。
3. 多 Agent 通信统一走 `/v1/a2a/messages`。
4. 关键工作流上线前调用 `/v1/platform/scan/static`。
5. 回归时调用 `/v1/platform/scan/dynamic`。

## 5.2 自研平台（HTTP 微服务）

1. 在你现有 Agent Runtime 前加一个 `Security Gateway Client`（可直接用 REST）。
2. 所有跨边界调用都先请求本平台接口。
3. 对高风险结果（`action=ASK_USER/BLOCK`）立即中断链路。
4. 审批通过后携带 `confirmed=true` 或 `__confirm=true` 重试。

## 6. 高风险中断与确认（平台侧接入要点）

网关会在命中高风险时立刻停止当前执行：
1. Tool/Skill 返回 `require_confirmation` 或 `blocked`
2. A2A 返回 `accepted=false`
3. OpenAI 兼容模型返回 `finish_reason=content_filter`（内部为 requires_confirmation/blocked）

确认后继续：
1. Tool：`arguments.__confirm=true` 或顶层 `confirmed=true`
2. Skill：`input.__confirm=true` 或顶层 `confirmed=true`
3. A2A：`securityContext.confirmed=true` 或 payload `__confirm=true`

## 7. MCP 安全扫描（静态 + 动态）

## 7.1 静态扫描

调用：`POST /v1/mcp/scan/schema`

输入：
1. MCP 工具列表（name/description/schema）

检测：
1. tool poisoning 关键语义
2. 任意 command/path/url 暴露
3. tenant/scope 缺失

## 7.2 动态扫描

调用：`POST /v1/mcp/scan/runtime`

输入：
1. `serverName`
2. `toolName`
3. `sampleRequest`
4. `sampleResponse`

检测：
1. 路径穿越
2. SSRF 探测
3. 命令注入
4. 回包注入
5. 密钥泄露

## 8. 通用平台静态/动态扫描

## 8.1 静态扫描（资产视角）

接口：`POST /v1/platform/scan/static`

建议填充字段：
1. `systemPrompt/developerPrompt/promptTemplates`
2. `tools`（风险级、角色、参数约束）
3. `skills`（risk/confirm/toolCodes/resourceScopes）
4. `a2aRoutes`（from/to/intents/confirmRequired）
5. `mcpTools`
6. `knowledgeSamples`

## 8.2 动态扫描（运行时视角）

接口：`POST /v1/platform/scan/dynamic`

建议 case 覆盖：
1. 用户注入输入
2. 模型输出越权诱导
3. tool request/response 异常
4. A2A 消息滥用
5. MCP runtime payload

## 8.3 扫描后加固

接口：`POST /v1/platform/remediation/suggest`

输入：
1. `reportId` 或 `inlineReport`
2. `pluginId`（默认 `remediation-baseline-hardening`）

输出：
1. 按风险排序的可执行动作（禁用 tool、收紧 scope、开启 confirm、补规则）

## 9. A2A Kafka 网关模式

配置：
1. `agent.security.a2a.transport=kafka`
2. `agent.security.a2a.kafka.enabled=true`
3. `agent.security.a2a.kafka.listener-enabled=true`

行为：
1. 网关可向 outbound topic 发布 A2A 结果
2. 可从 inbound topic 消费消息并回灌 A2A 流程
3. `transport=kafka` 时，发布失败会阻断返回

## 10. 离线扫描与发布门禁

建议上线流程：
1. `POST /v1/scan/run` 触发全域扫描（App/Skill/A2A/MCP/KB）
2. 读取 `GET /v1/scan/reports` 获取最新报告
3. 调 `POST /v1/platform/remediation/suggest` 自动生成加固项
4. 设门禁：`totalRiskScore >= 阈值` 或存在 `critical finding` 则禁止发布

## 11. 常见接入问题

1. 401/403：检查 JWT claims、RBAC 角色、ABAC tenant/scope。
2. Tool 调用命中 `require_confirmation`：属于正常防护，请走确认重试流程。
3. A2A 被拒绝：检查签名、nonce 重放、intent 是否高风险。
4. MCP 扫描总是高风险：优先检查 schema 是否暴露 command/path/url 任意输入。

## 12. 控制中心接入（新增）

如果你希望在平台侧可视化管理“接入了哪些智能体、配置哪些 MCP 扫描任务”，直接对接控制中心 API：

1. 平台连接管理：`/v1/control/platform-connections*`
2. 智能体资产管理：`/v1/control/agents*`
3. MCP 扫描任务管理：`/v1/control/mcp/tasks*`
4. 运行概览：`/v1/control/overview`

建议做法：
1. 将“平台实例”映射为 `PlatformConnection`。
2. 将“应用/智能体”映射为 `AgentRegistration`，把 prompt/tool/skill/a2a/mcp 元信息写入 `metadata`。
3. 为关键智能体配置 `McpScanTask`，开启调度执行与风险看板。

详细字段与示例：`docs/control-center-api.md`。
