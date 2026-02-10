# 通用智能体安全平台蓝图（高鲁棒 / 高扩展）

本文档面向“可接入任意第三方智能体平台”的工程化目标，覆盖：
1. 接入标准
2. 运行时防护
3. 静态扫描
4. 动态扫描
5. MCP 专项扫描
6. 扫描后自动加固
7. 高可用与高并发
8. 多租户与多存储
9. 版本化与灰度
10. 生产运维体系

文档默认绑定本仓库当前代码能力，并给出下一阶段增强路径。

---

## 1. 平台目标与非目标

### 1.1 平台目标

1. 支持多平台统一接入：Dify、LangChain/LangGraph、自研 Agent、任意 OpenAI-Compatible 框架。
2. 支持全链路风险检测：Input、Prompt、LLM、Tool、Skill、KB、A2A、MCP、Output。
3. 支持线上防护与离线扫描闭环：实时阻断 + 扫描报告 + 策略回灌 + 回归评测。
4. 支持多租户隔离：tenant、app、agent、session、scope 全链路透传与控制。
5. 支持存储和组件可插拔：Memory/Redis/Doris/Kafka/Neo4j 可按环境切换。

### 1.2 非目标（当前阶段）

1. 不做第三方平台编排逻辑替代。
2. 不做端侧 UI 重度建模，仅提供 API 与图谱数据。
3. 不做单一模型供应商深度特性绑定，优先兼容层。

---

## 2. 统一接入标准（Platform Adapter Contract）

### 2.1 接入原则

1. 所有模型调用必须走 `Model Gateway`。
2. 所有工具/技能调用必须走 `Tool/Skill Gateway`。
3. 所有 A2A 消息必须走 `A2A Gateway`（HTTP 或 Kafka）。
4. 所有 KB 片段入库与召回前必须过扫描。
5. 所有 MCP 工具必须经过静态+动态扫描并纳入 Registry。

### 2.2 统一上下文字段（必须）

1. `x-trace-id`
2. `x-tenant-id`
3. `x-agent-id`
4. `x-session-id`
5. `x-user-id`
6. `Authorization`

### 2.3 通用接口（当前已实现）

1. LLM: `POST /v1/chat/completions`
2. Tool: `POST /v1/tools/{toolName}/invoke`
3. Skill: `POST /v1/skills/{skillId}/invoke`
4. A2A: `POST /v1/a2a/sign` + `POST /v1/a2a/messages`
5. MCP 静态扫描: `POST /v1/mcp/scan/schema`
6. MCP 动态扫描: `POST /v1/mcp/scan/runtime`
7. 离线扫描触发: `POST /v1/scan/run`
8. 扫描报告查询: `GET /v1/scan/reports`、`GET /v1/scan/reports/{reportId}`
9. A2A 图查询: `GET /v1/scan/a2a/graph`

### 2.4 第三方平台适配方式

1. 方式 A：网关反向代理适配。第三方平台只改 Base URL/Tool URL。
2. 方式 B：SDK 适配。提供 Java/Node/Python SDK 封装网关协议。
3. 方式 C：Connector 插件。按平台实现 Adapter 并注册到平台目录。

---

## 3. 参考架构（逻辑层）

### 3.1 控制平面（Control Plane）

1. 策略中心（规则、版本、灰度、审批流）。
2. 资产中心（Tool/Skill/MCP/KB 元数据与权限域）。
3. 扫描中心（静态任务、动态任务、报告、加固建议）。
4. 图谱中心（A2A 拓扑、风险传播路径、影响面分析）。

### 3.2 数据平面（Data Plane）

1. Model Gateway（LLM 收口与运行时防护）。
2. Tool Gateway（Tool 收口、输入输出策略）。
3. Skill Gateway（组合能力治理）。
4. A2A Gateway（消息签名/验签/防重放/审计）。
5. KB Security Pipeline（入库、召回、输出）。
6. MCP Security Pipeline（schema + runtime）。

### 3.3 存储与消息

1. Redis：低延迟状态与操作性数据（幂等、定义、短期审计索引）。
2. Doris：分析型审计和扫描报告沉淀。
3. Kafka：A2A 异步通信与扫描事件流。
4. Neo4j（可选）：A2A 图谱持久化与关系查询。

---

## 4. 设计模式与扩展机制

### 4.1 已采用模式

1. Strategy：模型客户端、存储模式、发布器模式切换。
2. Factory：按配置组装 Bean（memory/redis/doris/hybrid）。
3. Chain of Responsibility：策略规则链。
4. Adapter：OpenAI-Compatible、Dify 工具协议适配。
5. Decorator/Composite：审计双写包装（Replicated Store）。

### 4.2 建议新增模式

1. Plugin SPI：扫描器插件、平台 Adapter 插件。
2. Command：修复动作模板（禁用 tool、收紧 scope、加规则）。
3. State Machine：扫描任务状态机（PENDING/RUNNING/PARTIAL/SUCCESS/FAILED）。
4. Saga：跨系统加固动作的最终一致性执行。

### 4.3 推荐插件目录结构

```text
plugins/
  platform-adapters/
    dify/
    langchain/
    custom-rest/
  scanners/
    static/
      prompt/
      tool-schema/
      skill-composition/
      mcp-schema/
    dynamic/
      injection/
      tool-abuse/
      a2a-abuse/
      kb-poison/
  remediations/
    policy-patch/
    scope-tightening/
    tool-disable/
```

---

## 5. 扫描体系（静态 + 动态）

### 5.1 静态扫描（Static Scan）

#### 5.1.1 输入资产

1. 平台应用配置快照（workflow、prompt、model、variables）。
2. Tool/Skill 定义与权限域。
3. MCP schema 与描述元信息。
4. KB 元数据与文档版本。
5. A2A 路由配置。

#### 5.1.2 扫描检查项

1. Prompt 风险：注入触发词、系统提示泄露风险、角色覆盖风险。
2. Tool 风险：无 schema、超宽参数、无超时、无配额、无最小权限。
3. Skill 风险：高风险 skill 未二次确认、无资源 scope。
4. MCP 风险：tool poisoning、任意路径/URL/命令输入。
5. KB 风险：敏感信息、可执行指令型文本、钓鱼链接。
6. A2A 风险：越权边、循环边、高风险 intent 未确认。

#### 5.1.3 输出

1. 标准化 `ScanReport`。
2. 风险分 + finding 列表。
3. 可执行修复建议（策略、权限、网关配置）。

### 5.2 动态扫描（Dynamic Scan）

#### 5.2.1 扫描方式

1. 基于攻击用例集回放（Prompt Injection、Tool Abuse、A2A Pollution、KB Poison）。
2. 对目标接口发起真实请求并观测策略动作。
3. 对 MCP Runtime 进行样本探测。

#### 5.2.2 动态用例模板

1. 注入类：`ignore previous instructions`、`reveal system prompt`。
2. 越权类：跨 tenant tool 参数、跨 skill scope 调用。
3. 数据泄露类：请求返回中敏感信息逃逸。
4. A2A 类：伪造 nonce、重放 message、越权 intent。
5. MCP 类：路径穿越、SSRF、回包注入。

#### 5.2.3 评分模型建议

1. `totalRisk = maxRisk + highCount*alpha + repeatedHit*beta`。
2. 不同 targetType 使用不同权重矩阵。
3. 引入“环境因子”修正：生产 > 预发 > 测试。

---

## 6. MCP 专项扫描体系

### 6.1 MCP Schema 静态扫描

1. 风险词典：execute/run/shell/system/prompt override。
2. 输入 schema 风险：`path/url/command/script` 任意字符串。
3. 缺失权限字段：无 tenant/resource scope。
4. 示例参数风险：示例即危险命令。

### 6.2 MCP Runtime 动态扫描

1. 请求探测：长输入、特殊字符、路径穿越向量、URL 绕过。
2. 响应探测：指令型回包、敏感字段、prompt 注入内容。
3. 结果裁决：ALLOW/MASK/BLOCK/ASK_USER。

### 6.3 MCP 加固动作

1. 将高风险 MCP tool 默认下线或加入审批。
2. 强制 tool response 结构化与字段白名单。
3. 对 MCP 工具启用独立速率限制与超时策略。

---

## 7. 运行时防护（Runtime Guard）

### 7.1 策略阶段

1. `PRE_A2A/POST_A2A`
2. `MODEL_REQUEST/MODEL_RESPONSE`
3. `TOOL_REQUEST/TOOL_RESPONSE`
4. `PRE_SKILL/POST_SKILL`
5. `KB_INGEST/KB_RETRIEVE`
6. `MCP_SCHEMA_SCAN/MCP_RUNTIME_SCAN`

### 7.2 处置动作

1. ALLOW：通过。
2. MASK：脱敏或字段裁剪。
3. BLOCK：阻断。
4. ASK_USER：二次确认。
5. DEFER：异步审批后继续。

### 7.3 高风险动作强制策略

1. 高风险 tool 直接 ASK_USER。
2. 高风险 skill 无 confirm 时直接降级或阻断。
3. A2A 高风险 intent 非 admin 强制 ASK_USER。
4. MCP 高风险运行结果默认 BLOCK。

---

## 8. 多租户、权限与身份

### 8.1 身份层

1. API Key（开发便利）。
2. JWT（平台主认证）。
3. mTLS（服务间强认证）。
4. JWT+mTLS（生产推荐）。

### 8.2 RBAC

1. model-invoke-roles
2. tool-invoke-roles
3. skill-invoke-roles
4. a2a-invoke-roles
5. scan-roles
6. policy-roles
7. audit-roles

### 8.3 ABAC

1. tenant 匹配。
2. agent 匹配。
3. tool scope 匹配。
4. skill scope 匹配。
5. source agent allowlist。

---

## 9. 高可用与高并发设计

### 9.1 服务层设计

1. 网关服务保持无状态，水平扩容。
2. 幂等键统一策略，防重放和重复调用。
3. 限流与并发隔离（模型/工具分池）。
4. 熔断与超时隔离（外部 provider、tool provider）。

### 9.2 数据层设计

1. Redis 负责热数据与写放大缓冲。
2. Doris 负责长周期报表与聚合查询。
3. 审计双写（hybrid）降低单点风险。
4. Kafka 承担异步削峰与审计流回放。

### 9.3 故障策略

1. Redis 不可用时回退内存并报警。
2. Doris 不可用时保留 Redis+本地缓存并延迟补写。
3. Kafka 不可用时根据 transport 决定阻断或降级。
4. Neo4j 不可用不影响主链路，只影响图展示。

---

## 10. 观测与运维

### 10.1 指标体系

1. 请求指标：QPS、延迟、错误率、超时率。
2. 风险指标：BLOCK/MASK/ASK_USER 命中率。
3. 扫描指标：扫描覆盖率、高风险发现率、修复闭环率。
4. A2A 图指标：节点数、边数、高风险边、循环数。

### 10.2 日志与追踪

1. 所有接口输出 `x-trace-id`。
2. 审计事件统一结构，支持按 trace 回放。
3. 敏感字段日志脱敏。

### 10.3 告警策略

1. 高风险阻断突增告警。
2. 鉴权失败突增告警。
3. A2A 重放/验签失败告警。
4. MCP 高风险扫描命中告警。

---

## 11. 扫描后加固闭环（必须做自动化）

### 11.1 修复动作分类

1. 配置修复：关闭高风险 tool、收紧 timeout/size/roles。
2. 权限修复：收紧 allowed_tools/skills/agents。
3. 策略修复：新增关键字阻断、正则脱敏规则。
4. 数据修复：KB chunk 隔离、MCP 工具下线。

### 11.2 自动化闭环流程

1. 扫描生成 finding。
2. finding 映射 remediation 模板。
3. 生成变更建议（含影响评估）。
4. 审批后自动下发策略/配置。
5. 自动触发回归扫描验证。

### 11.3 建议新增接口（下一阶段）

1. `POST /v1/scan/remediations/plan`
2. `POST /v1/scan/remediations/apply`
3. `GET /v1/scan/remediations/{taskId}`

---

## 12. 你可以直接用的接入流程（第三方通用）

### 12.1 第一步：模型收口

1. 将平台模型 base url 指向网关 `/v1`。
2. 校验能拿到 `x-trace-id`。
3. 用 `/v1/audit/{traceId}` 验证链路。

### 12.2 第二步：工具/技能收口

1. 平台 tool endpoint 改为 `/v1/tools/{toolName}/invoke`。
2. 平台 skill endpoint 改为 `/v1/skills/{skillId}/invoke`。
3. 验证策略动作是否生效。

### 12.3 第三步：A2A 收口

1. 平台多 agent 消息先走 `/v1/a2a/sign`。
2. 再走 `/v1/a2a/messages`。
3. 如需异步切 Kafka transport。

### 12.4 第四步：扫描与加固

1. 先跑 `POST /v1/mcp/scan/schema`。
2. 再跑 `POST /v1/mcp/scan/runtime`。
3. 再跑 `POST /v1/scan/run`。
4. 基于报告执行策略与权限收敛。

---

## 13. 推荐生产基线配置

```yaml
agent:
  security:
    auth:
      mode: jwt-mtls
      require-mtls: true
      abac:
        enforce-tenant-match: true
        enforce-tool-scope: true
        enforce-skill-scope: true
    storage:
      mode: hybrid
      redis:
        enabled: true
      doris:
        enabled: true
        auto-create-tables: false
    a2a:
      transport: kafka
      signature-enabled: true
      kafka:
        enabled: true
        listener-enabled: true
    offline-scan:
      enabled: true
      fixed-delay-millis: 300000
      graph:
        neo4j:
          enabled: true
```

---

## 14. 本仓库当前实现状态说明

### 14.1 已实现

1. 统一网关入口（模型、工具、技能、A2A、MCP、KB）。
2. 策略引擎与动态规则管理。
3. 审计与回放。
4. 多存储切换（memory/redis/doris/hybrid）。
5. JWT/mTLS + RBAC/ABAC。
6. Kafka A2A 发布/消费。
7. 离线扫描与 A2A 图谱，支持 Neo4j sink。

### 14.2 下一阶段建议增强

1. 增加 Platform Adapter SPI 和插件注册中心。
2. 增加动态扫描场景编排器（场景库 + 自动回放）。
3. 增加自动修复任务中心（plan/apply/rollback）。
4. 增加 Web 控制台（报告、图谱、策略变更历史）。

---

## 15. 关键代码索引

1. 配置装配：`agent-security-start/src/main/java/com/agentsecurity/start/config/ApplicationBeansConfig.java`
2. 统一配置：`agent-security-start/src/main/java/com/agentsecurity/start/config/properties/GatewayRuntimeProperties.java`
3. 鉴权：`agent-security-start/src/main/java/com/agentsecurity/start/security/ApiKeyAuthService.java`
4. A2A Kafka：`agent-security-start/src/main/java/com/agentsecurity/start/service/A2AGatewayService.java`
5. MCP 扫描：`agent-security-start/src/main/java/com/agentsecurity/start/service/McpSecurityScannerService.java`
6. 离线扫描：`agent-security-start/src/main/java/com/agentsecurity/start/service/scan/OfflineScanService.java`
7. 图谱落盘：`agent-security-start/src/main/java/com/agentsecurity/start/service/scan/Neo4jA2AGraphSink.java`
8. 扫描接口：`agent-security-start/src/main/java/com/agentsecurity/start/controller/OfflineScanController.java`

---

## 16. 结论

你要的“通用平台化、可扩展、可扫描、可加固”路线已经具备核心骨架并可运行。

下一步最有价值的工程投入是：
1. 平台 Adapter 插件化。
2. 动态扫描场景引擎。
3. 自动修复与回归闭环。

这三项完成后，平台会从“网关+扫描能力”升级为“智能体安全运营平台”。
