# Dify Service API 台账同步（Docker 测试版）

目标：在控制台配置 Dify 信息后，通过 **公开 Service API**（`/v1/parameters`）把 Dify 应用台账同步到本平台 `Agent 资产`。

适用：Dify 使用 Docker 部署，网关端口 `8087`。

## 1. 能同步什么，不能同步什么

1. 能同步：
- 你在连接配置里声明的 Dify App（`authConfig.serviceCatalog.apps`）
- 每个 App 的基础参数（来自 `/v1/parameters`）
- 同步后自动写入 `AgentRegistration`（控制台 `智能体资产` 可见）

2. 不能同步（仅靠公开 Service API）：
- 自动“枚举整个 workspace 所有应用”
- console 侧资源（workspace、成员、插件市场详情等）

说明：Dify 公开 Service API 是按 **单个 App API Key** 访问，不是 workspace inventory API。

## 2. 前置条件

1. 你的网关服务已启动：`http://localhost:8087`
2. Dify Docker 已启动，并将端口映射到宿主机（例如 `80 -> 80`）
3. 你至少有一个 Dify 应用的 `App API Key`

## 3. 控制台配置（平台接入）

进入 `控制中心 -> 平台接入`，创建/编辑一个 `dify` 连接，关键字段：

1. `platformType`: `dify`
2. `adapterPluginId`: `adapter-dify`
3. `baseUrl`: `http://localhost`（网关在宿主机时，网关调用 Docker Dify）
4. `authConfig.serviceCatalog.apps`: 至少 1 个 app 配置，例如：

```json
{
  "serviceCatalog": {
    "pruneMissingAgents": false,
    "apps": [
      {
        "appId": "app-001",
        "appApiKey": "app-xxxxxxxx",
        "appType": "chat",
        "agentName": "dify-chat-agent",
        "runtimeType": "dify-chat",
        "enabled": true
      }
    ]
  }
}
```

保存后点击 `同步`（调用 `/v1/control/platform-connections/{id}/sync`）。

## 4. 一键脚本验证（推荐）

已提供脚本：`scripts/verify_dify_service_catalog_sync.sh`

### 4.1 最小可运行命令

```bash
DIFY_APP_API_KEY=app-xxxxxxxx \
DIFY_APP_ID=app-001 \
./scripts/verify_dify_service_catalog_sync.sh
```

### 4.2 常用 Docker 参数

```bash
GATEWAY_BASE_URL=http://localhost:8087 \
TENANT_ID=default-tenant \
CONTROL_ROLES=ops \
DIFY_BASE_URL=http://localhost \
DIFY_APP_TYPE=chat \
DIFY_AGENT_NAME=dify-chat-agent \
DIFY_APP_API_KEY=app-xxxxxxxx \
DIFY_APP_ID=app-001 \
./scripts/verify_dify_service_catalog_sync.sh
```

## 5. 成功判定

1. 同步接口返回 `summary.syncMode = dify-service-api`
2. `summary.syncedAgents >= 1`
3. `summary.appResults` 至少有 1 条 `status=SYNCED`
4. `GET /v1/control/agents?connectionId=...` 能看到新资产
5. `GET /v1/control/overview` 中请求类型出现 `control-sync`

## 6. 常见问题

1. `missing api key`
- 你在 `apps[]` 里没填 `appApiKey`，或为空

2. `dify service api call failed: status=401`
- App API Key 不对，或填成了别的 token

3. 同步后没有 Agent
- 检查 `apps[].enabled` 是否误设为 `false`
- 查看同步返回 `appResults` 的 `FAILED/SKIPPED` 原因

4. `baseUrl` 怎么填
- 网关在宿主机、Dify 在 Docker（端口已映射到宿主机）：`http://localhost`
- 网关在 Docker、Dify 在宿主机：`http://host.docker.internal`
- 网关在 Docker、Dify 也在 Docker：`http://<dify-api容器名>:5001`（同一 Docker network）

## 7. 与“全量观测”的关系

Service API 台账同步解决的是“资产登记与可见性”，不是流量劫持。  
要做到更接近全量，还要结合：

1. 模型 Base URL 走 `8087`
2. 工具 OpenAPI 指向 `8087`
3. Dify 出口统一走代理（`HTTP_PROXY/HTTPS_PROXY`）

参考：`docs/dify/dify-full-proxy-observability-readme.md`

如果你要“一次接入整个 Dify workspace”而不是逐个 app 配 key，请改用：`docs/dify/dify-workspace-catalog-sync-readme.md`
