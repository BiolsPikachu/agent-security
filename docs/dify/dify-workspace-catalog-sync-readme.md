# Dify Workspace 全量台账同步（PostgreSQL）

目标：不再按单个 `App API Key` 配置，而是直接从 Dify Workspace 的 PostgreSQL 拉取应用清单，自动同步到控制中心 `智能体资产`。

适用：
1. Dify Docker 部署
2. Dify 非容器（源码）部署
3. 你希望“一次接入整个 Dify workspace”

## 1. 能力边界

同步内容（按当前实现）：
1. `apps`：应用基础信息（name/mode/status/enable_api）
2. `workflows`：最新版本工作流摘要（节点数、节点类型、features 摘要）
3. `app_mcp_servers`：每个 app 绑定的 MCP server 元数据
4. `api_tokens`：app token 摘要（仅前缀 + 时间，不回传明文）
5. `app_triggers`：trigger 数量摘要

限制：
1. 这是“台账同步”，不是流量劫持
2. 要做到调用全量观测，还需要配合模型/工具走 `8087` + 出口代理

## 2. 连接配置（平台接入）

进入 `控制中心 -> 平台接入`，创建/编辑 `dify` 连接，`authConfig` 使用：

```json
{
  "workspaceCatalog": {
    "enabled": true,
    "tenantId": "c91d2b26-ead7-414c-aa9a-df9b61d2ddb9",
    "includeDisabledApps": true,
    "requireEnableApi": false,
    "pruneMissingAgents": false,
    "includeApiTokens": true,
    "includeWorkflows": true,
    "includeMcpServers": true,
    "includeTriggers": true,
    "postgres": {
      "jdbcUrl": "jdbc:postgresql://localhost:5432/dify",
      "username": "postgres",
      "password": "difyai123456",
      "driverJarPath": "~/.m2/repository/org/postgresql/postgresql/42.7.5/postgresql-42.7.5.jar",
      "maxAppsPerSync": 500,
      "connectTimeoutMillis": 3000,
      "queryTimeoutMillis": 10000
    }
  }
}
```

说明：
1. `workspaceCatalog` 配置存在时，`/sync` 会优先走 workspace 同步模式
2. 如果 `workspaceCatalog` 不存在，才会走 `serviceCatalog.apps`（单应用模式）

## 3. Docker 与非容器 JDBC 地址

`jdbcUrl` 填法看“网关进程运行位置”：

1. 网关在宿主机，Dify Postgres 映射到宿主机端口：
- `jdbc:postgresql://localhost:5432/dify`

2. 网关在 Docker，Dify Postgres 在宿主机：
- `jdbc:postgresql://host.docker.internal:5432/dify`

3. 网关与 Dify Postgres 都在同一 Docker network：
- `jdbc:postgresql://docker-db_postgres-1:5432/dify`

## 4. 一键验证脚本

脚本：`scripts/verify_dify_workspace_catalog_sync.sh`

最小命令：

```bash
./scripts/verify_dify_workspace_catalog_sync.sh
```

常用参数（Docker 本机）：

```bash
GATEWAY_BASE_URL=http://localhost:8087 \
TENANT_ID=default-tenant \
CONTROL_ROLES=ops \
DIFY_BASE_URL=http://localhost \
DIFY_DB_JDBC_URL=jdbc:postgresql://localhost:5432/dify \
DIFY_DB_USERNAME=postgres \
DIFY_DB_PASSWORD=difyai123456 \
DIFY_DB_DRIVER_JAR_PATH=~/.m2/repository/org/postgresql/postgresql/42.7.5/postgresql-42.7.5.jar \
./scripts/verify_dify_workspace_catalog_sync.sh
```

如果只同步某个 Dify tenant/workspace：

```bash
DIFY_DB_TENANT_ID=c91d2b26-ead7-414c-aa9a-df9b61d2ddb9 \
./scripts/verify_dify_workspace_catalog_sync.sh
```

## 5. 成功判定

1. `/sync` 返回：`summary.syncMode = dify-workspace-postgres`
2. `summary.syncedAgents >= 1`
3. `GET /v1/control/agents?connectionId=...` 能看到批量同步资产
4. `overview.recentRequestTypeCounts` 里出现 `control-sync`

## 6. 常见问题

1. `failed to query dify workspace catalog from postgres`
- JDBC 地址、用户名、密码不对，或网关到 DB 不通

2. `PostgreSQL JDBC driver not found`
- 设置 `workspaceCatalog.postgres.driverJarPath`（或环境变量 `DIFY_DB_DRIVER_JAR_PATH`）指向本机 PostgreSQL JDBC jar

3. 同步数量为 0
- `tenantId` 过滤错了；先去掉 `tenantId` 试一次

4. Docker 默认没开放 Postgres 端口
- 给 Dify Postgres 增加端口映射，或让网关进同一 Docker network

5. 仍想做“调用流量全量观测”
- 继续按：`docs/dify/dify-full-proxy-observability-readme.md`
