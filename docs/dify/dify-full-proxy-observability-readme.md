# Dify 全量代理与全量观测（8087，兼容 Docker / 非容器）

目标：让 Dify 的模型调用、工具调用、插件外呼都尽量进入代理链路，并把智能体/MCP 任务纳入控制平面。

## 1. “全量”的边界

只把模型供应商 Base URL 指向 `8087`，只能覆盖模型请求和你显式接入的工具请求。  
要接近全量，需要同时做两层收口：

1. 网络层：Dify 出口都走 HTTP(S) 代理。
2. 资产层：把平台连接、智能体、MCP 任务写入 `/v1/control/*`。

## 2. 部署模式与关键配置

1. Docker 部署 Dify
   - 模型 Base URL：`http://host.docker.internal:8087`
   - 工具 OpenAPI：`docs/dify/tool-gateway-openapi.compat.docker-host.yaml`
2. 非容器（源码/本机）部署 Dify
   - 模型 Base URL：`http://localhost:8087`
   - 工具 OpenAPI：`docs/dify/tool-gateway-openapi.compat.yaml`

## 3. 网络层全量代理

### 3.1 Docker 模式

1. 在 Dify compose 目录应用覆盖：
```bash
docker compose -f docker-compose.yaml -f docker-compose.proxy.override.yaml up -d
```
模板：`docs/dify/examples/docker-compose.proxy.override.yaml`

严格模式（推荐）：
```bash
docker compose -f docker-compose.yaml -f docker-compose.proxy.override.strict.yaml up -d
```
模板：`docs/dify/examples/docker-compose.proxy.override.strict.yaml`

2. 处理 SSRF 放行（避免 `blocked by SSRF protection`）：
   - 模板：`docs/dify/examples/squid-allow-agent-security.conf`
   - 放行 `host.docker.internal:8087` 的规则必须在 `deny localnet` 之前
   - 重启：
```bash
docker restart docker-ssrf_proxy-1 docker-api-1 docker-worker-1 docker-worker_beat-1 docker-plugin_daemon-1 docker-sandbox-1
```

严格 ACL（可选）：
1. 使用 `docs/dify/examples/squid-strict-egress.conf`
2. 只放行网关与模型供应商域名
3. 其余外呼全部 `deny all`

### 3.2 非容器（源码/本机）模式

1. 给 Dify API / Worker / Plugin Daemon 进程注入代理环境变量。示例模板：  
   `docs/dify/examples/dify-source-proxy.env.example`
2. 启动 Dify 前加载该环境变量，例如：
```bash
set -a
source docs/dify/examples/dify-source-proxy.env.example
set +a
```
3. 若希望“网关请求也必须经过代理”，不要把网关域名放进 `NO_PROXY`。

## 4. 业务层入口统一到 8087

1. 模型供应商：OpenAI-API-compatible
   - `API endpoint URL`: Docker=`http://host.docker.internal:8087`；非容器=`http://localhost:8087`
   - `API Key`: 网关 key（默认 `change-me-for-production`）
   - 模型名：后端可用模型（如 `qwen-plus`）
2. 工具导入：`工具 -> OpenAPI 导入`
   - Docker：`docs/dify/tool-gateway-openapi.compat.docker-host.yaml`
   - 非容器：`docs/dify/tool-gateway-openapi.compat.yaml`

## 5. 一键验证（双模式）

### 5.1 网络收口检查

Docker 场景：
```bash
DIFY_DEPLOY_MODE=docker ./scripts/check_dify_proxy_env.sh
```

如果你的代理服务名不是 `ssrf_proxy`，可指定：
```bash
DIFY_DEPLOY_MODE=docker DOCKER_PROXY_URL=http://<your-proxy-host>:<port> ./scripts/check_dify_proxy_env.sh
```

严格出口检查（直接外呼应失败）：
```bash
DIFY_DEPLOY_MODE=docker \
STRICT_EGRESS=true \
STRICT_EGRESS_TEST_URL=https://example.com \
./scripts/check_dify_proxy_env.sh
```

非容器场景：
```bash
DIFY_DEPLOY_MODE=host \
GATEWAY_URL_HOST=http://localhost:8087/actuator/health \
LOCAL_PROXY_URL=http://127.0.0.1:3128 \
DIFY_BASE_URL=http://localhost \
./scripts/check_dify_proxy_env.sh
```

### 5.2 模型/工具/审计链路

```bash
./scripts/verify_dify_e2e.sh
```

可选：带 Dify 应用 API 调用
```bash
DIFY_BASE_URL=http://localhost \
DIFY_APP_API_KEY=<your_dify_app_key> \
DIFY_APP_TYPE=chat \
./scripts/verify_dify_e2e.sh
```

### 5.3 控制平面纳管（智能体/MCP）

Docker 场景：
```bash
DIFY_DEPLOY_MODE=docker ./scripts/verify_control_plane_e2e.sh
```

非容器场景：
```bash
DIFY_DEPLOY_MODE=host ./scripts/verify_control_plane_e2e.sh
```

脚本会自动创建：
1. `platform-connection`
2. `agent registration`
3. `mcp task` 并触发一次执行
4. `task runs` 与 `tenant recent runs`

### 5.4 一键全量观测验证（推荐）

这条命令会依次触发：
1. Dify 工具调用（weather/db）
2. 控制平面资产纳管（平台连接/智能体/MCP 任务）
3. 模型调用、技能调用、A2A 调用、MCP 扫描、KB 入库/检索
4. 最后自动拉取 `/v1/control/overview` 输出调用类型与流程类型覆盖率

```bash
./scripts/verify_full_observability_e2e.sh
```

可选参数：
```bash
MODEL_NAME=qwen-plus \
DIFY_DEPLOY_MODE=docker \
STRICT_EXPECT_ALL_TYPES=true \
./scripts/verify_full_observability_e2e.sh
```

### 5.5 控制台可视化检查

打开控制台 `控制中心 -> 控制总览`，确认以下字段有数据：

1. 资产计数：平台连接、智能体、MCP 任务
2. 调用类型：`recentRequestTypeCounts`
3. 事件类型：`recentEventTypeCounts`
4. 决策分布：`recentDecisionCounts`
5. 流程链路：`recentTraceFlows`
6. 覆盖率接口：`/v1/control/coverage`

### 5.6 Service API 台账同步（Docker）

如果你希望“在平台接入页配置 Dify 后，一键同步智能体资产”，可直接跑：

```bash
DIFY_APP_API_KEY=<your_dify_app_key> \
DIFY_APP_ID=<your_dify_app_id> \
./scripts/verify_dify_service_catalog_sync.sh
```

详见：`docs/dify/dify-service-catalog-sync-docker-readme.md`

### 5.7 Workspace PostgreSQL 全量台账同步（推荐）

如果你要“整个平台接入”而不是逐个 app 配置 API Key，可直接跑：

```bash
./scripts/verify_dify_workspace_catalog_sync.sh
```

如果网关和 Dify Postgres 都在宿主机，默认 JDBC 即可；否则按网络拓扑改 `DIFY_DB_JDBC_URL`。

详见：`docs/dify/dify-workspace-catalog-sync-readme.md`

### 5.8 覆盖率对账接口（新增）

```bash
curl -sS "http://localhost:8087/v1/control/coverage?tenantId=default-tenant&refreshWorkspace=false" \
  -H "Authorization: Bearer change-me-for-production" \
  -H "x-roles: ops"
```

当你需要实时回源 Dify PostgreSQL 做资产对账：
```bash
curl -sS "http://localhost:8087/v1/control/coverage?tenantId=default-tenant&refreshWorkspace=true" \
  -H "Authorization: Bearer change-me-for-production" \
  -H "x-roles: ops"
```

## 6. 如何判定“严格全量代理”有效

1. 网络检查脚本显示代理环境完整。
2. Dify 工具测试不再出现 SSRF blocked。
3. 8087 后端日志可见模型与工具调用。
4. 代理日志可见插件/外呼记录。
5. 控制台总览可见调用类型、事件类型、最近 trace 流程。
6. `/v1/control/mcp/runs` 能看到执行记录。
7. 代理停掉后，Dify 外呼应明显失败（证明无旁路出口）。

严格模式配置要点：

1. Docker 模式下，`NO_PROXY` 不要包含网关地址和外网目标域名。
2. 非容器模式下，Dify 进程必须继承 `HTTP_PROXY/HTTPS_PROXY`。
3. 网络层只放行 Dify 到代理地址，不放行直连外网。

## 7. 业务逻辑是否需要改

当前后端业务逻辑无需改动，已兼容双模式。  
本次仅补齐“运行时兼容层”：

1. `scripts/check_dify_proxy_env.sh` 支持 `host/docker/auto`。
2. `scripts/verify_control_plane_e2e.sh` 根据部署模式自动选择 `baseUrl`。
3. 文档新增非容器代理与验证路径。

如果你后续要做到“强制所有请求都不旁路”，需要在部署侧再加网络策略（例如只允许 Dify 出口访问代理地址）。

## 8. ABP（Agent 行为边界）增强

已支持在网关侧配置 Agent Behavior Policy（ABP），用于约束不同 Agent 的运行行为边界：

```yaml
agent:
  security:
    policy:
      behavior-boundary:
        enabled: true
        rules:
          - name: block-finance-db-query
            enabled: true
            action: BLOCK
            risk-score: 95
            reason: finance agent cannot call db.query directly
            phases: [TOOL_REQUEST]
            tenant-ids: [default-tenant]
            agent-ids: [finance-agent]
            caller-roles: [service]
            deny-tools: [db.query]
```

支持的 deny 维度：
1. `deny-models`
2. `deny-tools`
3. `deny-skills`
4. `deny-a2a-intents`
5. `deny-kb-doc-ids`
6. `deny-mcp-tools`
7. `payload-keywords`

命中后会进入 `POLICY_HIT`，并在控制台总览显示 `recentTopPolicyRules`，可直接观察哪条 ABP 在生效。

ABP 快速验证：
```bash
./scripts/verify_abp_runtime_guard.sh
```
