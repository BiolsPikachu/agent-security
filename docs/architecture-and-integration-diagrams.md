# 平台架构图与接入使用图

本文档提供 4 张可直接渲染的 Mermaid 图：
1. 平台总体架构图
2. 三方平台接入拓扑图
3. 在线运行时使用时序图（含高风险中断与确认重试）
4. 离线扫描与加固闭环图
5. 控制中心（服务端控制模块）架构图

适用于 Dify、LangChain/LangGraph、自研智能体平台接入本项目。

---

## 1. 平台总体架构图

```mermaid
flowchart TB
    subgraph Access["接入层（第三方平台）"]
        Dify["Dify"]
        LC["LangChain / LangGraph"]
        Custom["自研 Agent 平台"]
    end

    APIGW["Agent Security API（/v1/*）"]
    Auth["鉴权中心\nJWT / mTLS / RBAC / ABAC"]
    Limit["并发与限流"]

    subgraph Runtime["运行时防护平面"]
        MGW["Model Gateway"]
        TGW["Tool Gateway"]
        SGW["Skill Gateway"]
        A2AGW["A2A Gateway\nHTTP / Kafka"]
        KBS["KB Security\nIngest / Retrieve"]
        MCPS["MCP Security\nSchema / Runtime"]
    end

    Policy["Policy Engine\nALLOW / MASK / BLOCK / ASK_USER"]
    Audit["Audit & Trace Center"]
    Scan["Offline Scan Center\nApp / Skill / A2A / MCP / KB"]
    Plugin["Platform Plugin Registry\nAdapter / Scanner / Remediation"]

    subgraph Infra["存储与基础设施"]
        Redis["Redis\n操作型数据 / 幂等 / 定义缓存"]
        Doris["Doris\n审计与报告"]
        Kafka["Kafka\nA2A 异步总线"]
        Neo4j["Neo4j（可选）\nA2A 图谱"]
    end

    subgraph Targets["外部资源"]
        LLM["LLM Providers"]
        Tools["Tool Backends\nHTTP / DB / 内部服务"]
        KB["KB / Vector Store"]
        MCP["MCP Servers"]
    end

    Dify --> APIGW
    LC --> APIGW
    Custom --> APIGW

    APIGW --> Auth
    APIGW --> Limit

    APIGW --> MGW
    APIGW --> TGW
    APIGW --> SGW
    APIGW --> A2AGW
    APIGW --> KBS
    APIGW --> MCPS

    MGW --> Policy
    TGW --> Policy
    SGW --> Policy
    A2AGW --> Policy
    KBS --> Policy
    MCPS --> Policy

    MGW --> LLM
    TGW --> Tools
    SGW --> TGW
    A2AGW --> Kafka
    KBS --> KB
    MCPS --> MCP

    MGW --> Audit
    TGW --> Audit
    SGW --> Audit
    A2AGW --> Audit
    KBS --> Audit
    MCPS --> Audit
    Policy --> Audit

    Audit --> Redis
    Audit --> Doris
    Scan --> Redis
    Scan --> Doris
    Scan --> Neo4j
    Scan --> Audit
    Plugin --> Scan
```

---

## 2. 三方平台接入拓扑图

```mermaid
flowchart LR
    TP1["Dify"]
    TP2["LangChain / LangGraph"]
    TP3["自研平台"]

    subgraph Endpoints["统一接入 API"]
        E1["/v1/chat/completions"]
        E2["/v1/tools/{toolName}/invoke"]
        E3["/v1/skills/{skillId}/invoke"]
        E4["/v1/a2a/sign + /v1/a2a/messages"]
        E5["/v1/platform/scan/static|dynamic"]
        E6["/v1/mcp/scan/schema|runtime"]
        E7["/v1/platform/remediation/suggest"]
    end

    TP1 --> E1
    TP1 --> E2
    TP1 --> E3

    TP2 --> E1
    TP2 --> E2
    TP2 --> E4
    TP2 --> E5

    TP3 --> E1
    TP3 --> E2
    TP3 --> E3
    TP3 --> E4
    TP3 --> E5
    TP3 --> E6
    TP3 --> E7

    Headers["透传上下文 Header\nx-trace-id / x-tenant-id / x-agent-id / x-session-id / x-user-id"] --- Endpoints
    Auth["Authorization\nAPI Key / JWT / mTLS / JWT+mTLS"] --- Endpoints
```

---

## 3. 在线运行时使用图（含高风险中断）

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant P as 三方智能体平台
    participant G as Agent Security 网关
    participant PE as Policy Engine
    participant L as LLM/Tool 后端

    U->>P: 提问 / 执行动作
    P->>G: /v1/chat/completions（含 trace/tenant/user）
    G->>PE: PRE_MODEL 检查

    alt 高风险
        PE-->>G: ASK_USER 或 BLOCK
        G-->>P: 中断返回（x-policy-action, reason）
        P-->>U: 提示风险并请求确认
        U->>P: 确认继续
        P->>G: 重试请求（confirmed=true）
        G->>PE: PRE_MODEL 再检查（confirmed）
        PE-->>G: ALLOW
    else 低风险
        PE-->>G: ALLOW
    end

    G->>L: 转发模型/工具请求
    L-->>G: 响应
    G->>PE: POST_MODEL/POST_TOOL 检查
    PE-->>G: ALLOW/MASK/BLOCK/ASK_USER
    G-->>P: 返回结果 + x-trace-id + x-policy-action
    P-->>U: 输出最终结果
```

---

## 4. 离线扫描与加固闭环图

```mermaid
flowchart TD
    CI["CI/CD 或 安全运营"] --> S1["触发扫描\nPOST /v1/platform/scan/static"]
    CI --> S2["触发动态扫描\nPOST /v1/platform/scan/dynamic"]
    CI --> S3["触发全域离线扫描\nPOST /v1/scan/run"]

    S1 --> R["生成 ScanReport\n风险分 + Findings"]
    S2 --> R
    S3 --> R

    R --> Q{"风险分是否超阈值?"}
    Q -- 是 --> Gate["发布门禁：阻止上线"]
    Q -- 否 --> Pass["允许发布"]

    R --> Fix["自动加固建议\nPOST /v1/platform/remediation/suggest"]
    Fix --> Ops["应用加固动作\n收紧 Scope / 新增规则 / 禁用高危 Tool"]
    Ops --> ReScan["重新扫描验证"]
    ReScan --> R

    R --> Graph["A2A 图谱分析\nGET /v1/scan/a2a/graph"]
```

---

## 5. 控制中心架构图

```mermaid
flowchart LR
    UI["控制台前端页面"] --> CAPI["Control API /v1/control/*"]
    CAPI --> CC["ControlCenterService"]

    CC --> PC["PlatformConnectionStore"]
    CC --> AG["AgentRegistrationStore"]
    CC --> MT["McpScanTaskStore"]
    CC --> MR["McpScanTaskRunStore"]
    CC --> US["UniversalPlatformScanService"]
    CC --> MS["McpSecurityScannerService"]
    CC --> SR["ScanReportStore"]

    SCH["ControlTaskSchedulerService"] --> CC

    PC --> RS[(Redis / Memory)]
    AG --> RS
    MT --> RS
    MR --> RS

    US --> SR
    MS --> SR
    SR --> DS[(Doris / Redis / Memory)]
```

---

## 6. 阅读建议

1. 先看第 1 张图理解平台分层和职责边界。
2. 再看第 2 张图确定你的平台要改哪些调用点。
3. 按第 3 张图接入运行时中断与确认重试逻辑。
4. 按第 4 张图把扫描与发布门禁纳入工程流程。
5. 用第 5 张图对齐控制台页面接口与后端服务边界。
