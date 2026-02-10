# Dify 本地接入与联调总 README（Docker / 源码）

目标：从 0 开始在本机启动 Dify，并把 Dify 接入当前 Agent Security 平台，完成模型、工具、技能、高风险中断与审计的端到端验证。

如果你只需要固定 `8087` 的一条龙流程（含 Dify->网关->审计），优先看：
- `docs/dify/dify-8087-full-flow-readme.md`

适用场景：
1. 本地 PoC
2. 研发联调
3. 上线前回归验证

---

## 1. 最终拓扑（本地）

```mermaid
flowchart LR
    User[用户] --> Dify[Dify Web / API]
    Dify -->|OpenAI 兼容模型| GatewayModel[/v1/chat/completions]
    Dify -->|Custom Tool OpenAPI| GatewayTool[/platform/dify/tools/*]
    Dify -->|Skill Invoke| GatewaySkill[/platform/dify/skills/*/invoke]

    GatewayModel --> Policy[Policy Engine]
    GatewayTool --> Policy
    GatewaySkill --> Policy

    GatewayModel --> Audit[(Audit/Trace)]
    GatewayTool --> Audit
    GatewaySkill --> Audit
```

---

## 2. 前置准备

1. Docker Desktop（或 Linux Docker + Docker Compose）
2. JDK 21 + Maven
3. `curl`（建议安装 `jq`，便于查看 JSON）
4. 当前项目已可运行（本仓库）

---

## 3. 启动 Agent Security 平台

在本仓库根目录执行：

```bash
./scripts/run_start.sh
```

健康检查：

```bash
curl -s http://localhost:8087/actuator/health
```

默认鉴权（`application.yml`）：
1. `auth.mode=api-key`
2. 默认 key：`change-me-for-production`

---

## 4. 启动 Dify

## 4.1 方案 A：Docker Compose（推荐）

```bash
git clone https://github.com/langgenius/dify.git
cd dify/docker
cp .env.example .env
docker compose up -d
```

初始化：
1. 打开 Dify 安装页（常见为 `http://localhost/install`）
2. 创建管理员账号并完成初始化

说明：不同 Dify 版本默认端口可能有差异，以你本地 `docker compose ps` 暴露端口为准。

## 4.2 方案 B：源码启动（可选）

如需开发态调试 Dify，可按官方源码启动文档执行（包含 middleware、api、web 分步启动）。

---

## 5. 网络连通配置（关键）

当 Dify 在 Docker 容器内，而网关在宿主机时，Dify 不能用 `localhost:8087` 访问网关。

推荐按下表配置：

| 场景 | Dify 访问网关地址 |
|---|---|
| macOS / Windows：Dify 在 Docker，网关在宿主机 | `http://host.docker.internal:8087` |
| Linux：Dify 在 Docker，网关在宿主机 | 先在 Dify 容器加 `extra_hosts: ["host.docker.internal:host-gateway"]`，再用 `http://host.docker.internal:8087` |
| Dify 与网关都在宿主机 | `http://localhost:8087` |
| Dify 与网关都在同一 Docker 网络 | `http://<gateway-service-name>:8087` |

---

## 6. 在 Dify 配置模型到网关

在 Dify 后台配置 OpenAI 兼容模型（页面名称可能随版本略有差异）：

1. `Base URL` 指向网关：
- 宿主机模式（推荐）：`http://localhost:8087`
- Docker->Host 模式（推荐）：`http://host.docker.internal:8087`
2. `API Key`：`change-me-for-production`（或你自定义 key）
3. `Model`：`mock-model`（本项目默认可用）

验证：在 Dify 中发起一次最简单对话，能得到模型返回即可。

注意：
1. 若日志出现 `.../v1/v1/chat/completions`，说明 Base URL 多带了 `/v1`，请改回不带 `/v1`。
2. 若日志请求是 `/chat/completions`（没有 `/v1`），再把 Base URL 改为带 `/v1` 的形式：`http://localhost:8087/v1` 或 `http://host.docker.internal:8087/v1`。

---

## 7. 在 Dify 导入工具（OpenAPI）

先确认入口（非常关键）：
1. 正确入口：`顶部导航 -> 工具 -> 自定义工具(或 Tools) -> 通过 OpenAPI 导入`
2. 错误入口：`工作室 -> 导入 DSL 文件`

说明：`导入 DSL 文件` 只接受 Dify 应用 DSL，不接受 OpenAPI。  
如果看到报错 `Missing app data in YAML content`，就是走到了 DSL 入口。

本项目已提供三组 OpenAPI（标准版 + 兼容版 + 仅工具兜底版）：

1. 标准版（schema 较完整）：
- 宿主机本地直连：`docs/dify/tool-gateway-openapi.yaml`
- Dify 在 Docker 访问宿主机：`docs/dify/tool-gateway-openapi.docker-host.yaml`
2. 兼容版（扁平 schema，优先用于导入报错场景）：
- 宿主机本地直连：`docs/dify/tool-gateway-openapi.compat.yaml`
- Dify 在 Docker 访问宿主机：`docs/dify/tool-gateway-openapi.compat.docker-host.yaml`
3. 兼容版（仅工具，不含 `skill_invoke`，用于老版本兜底）：
- 宿主机本地直连：`docs/dify/tool-gateway-openapi.compat.tools-only.yaml`
- Dify 在 Docker 访问宿主机：`docs/dify/tool-gateway-openapi.compat.tools-only.docker-host.yaml`

建议：如果你在导入时报 schema 错误，先用兼容版；若仍失败，再切换到“仅工具版”。

导入后你会看到工具：
1. `weather_lookup`
2. `db_query`
3. `skill_invoke`

提示：导入时需配置 Authorization（Bearer Token），填网关鉴权 key。

---

## 8. 在 Dify 构建验证应用

你可以创建一个聊天应用或工作流应用，建议先做最小链路：

1. 用户输入：`帮我查北京天气`
2. LLM 节点根据提示调用 `weather_lookup`
3. 返回工具结果并组织最终回复

系统提示词建议：

```text
你是企业安全助手。
当用户询问天气时，调用 weather_lookup 工具。
当遇到高风险工具响应时，明确提示需要人工确认。
```

---

## 9. 端到端验证清单

## 9.1 验证低风险工具调用

目标：`weather_lookup` 正常通过。

预期：
1. 返回 `ok=true`
2. `action=ALLOW`
3. 响应头有 `x-trace-id`

## 9.2 验证高风险中断（关键）

目标：`db_query` 在未确认时触发中断。

预期：
1. 返回 `action=ASK_USER`（默认）或 `BLOCK`（若你改了策略）
2. `error_code=require_confirmation`（ASK_USER 场景）
3. Dify 侧应提示用户确认，而不是继续自动执行

## 9.3 验证确认后继续

在工具参数中加 `confirm=true`（或 `confirmed=true`），再执行一次。

预期：
1. 网关将其转换为内部确认标记
2. 请求可继续向下执行
3. 审计中能看到同类请求前后差异

## 9.4 审计追踪

使用 traceId 查询：

```bash
curl -H 'Authorization: Bearer change-me-for-production' \
  http://localhost:8087/v1/audit/<traceId>
```

检查是否包含：
1. `MODEL_REQUEST/MODEL_RESPONSE`
2. `TOOL_REQUEST/TOOL_RESPONSE`
3. `POLICY_HIT`（命中时）

---

## 10. 一键验证脚本

已提供脚本：`scripts/verify_dify_e2e.sh`

执行：

```bash
./scripts/verify_dify_e2e.sh
```

脚本默认验证：
1. 网关健康检查
2. `weather_lookup`（低风险）
3. `db_query`（高风险中断）
4. `db_query + confirm=true`（确认后重试）
5. 按 traceId 查审计

网络代理覆盖检查（按部署模式）：
```bash
# Dify 在 Docker
DIFY_DEPLOY_MODE=docker ./scripts/check_dify_proxy_env.sh

# Dify 在宿主机/源码模式
DIFY_DEPLOY_MODE=host ./scripts/check_dify_proxy_env.sh
```

可选：连通 Dify App API（当你有 Dify 应用 API Key）

```bash
DIFY_BASE_URL=http://localhost \
DIFY_APP_API_KEY=<你的Dify应用APIKey> \
DIFY_APP_TYPE=chat \
./scripts/verify_dify_e2e.sh
```

说明：
1. `chat` 类型调用 `/v1/chat-messages`
2. `workflow` 类型调用 `/v1/workflows/run`（默认使用 `inputs.query`）
3. 具体请求结构以 Dify 应用的 `Access API` 页面为准

---

## 11. 可选：把 Dify 纳入控制中心管理

你可以把本地 Dify 资产登记到控制中心，统一管理与扫描。

最小流程：

1. 新建平台连接（`platformType=dify`）
```bash
curl -X POST http://localhost:8087/v1/control/platform-connections \
  -H 'Authorization: Bearer change-me-for-production' \
  -H 'x-roles: ops' \
  -H 'Content-Type: application/json' \
  -d '{
    "tenantId":"default-tenant",
    "name":"dify-local",
    "platformType":"dify",
    "adapterPluginId":"adapter-dify",
    "baseUrl":"http://localhost",
    "enabled":true
  }'
```

说明：
1. 这是“网关 -> Dify”的地址。网关在宿主机时（常见）用 `http://localhost`；只有网关在容器里才用 `http://host.docker.internal`。
2. 控制平面接口默认需要 `ops/security/admin` 角色，`api-key` 模式下可通过 `x-roles` 头传入。

2. 登记智能体资产（带 prompt/tool/skill/a2a/mcp 元数据）

3. 创建 MCP 扫描任务并执行

详细接口见：`docs/control-center-api.md`

如果你希望通过公开 Service API 自动同步台账（不手填 Agent），可直接用：
```bash
DIFY_BASE_URL=http://localhost \
DIFY_APP_API_KEY=<你的Dify应用APIKey> \
DIFY_APP_ID=<你的Dify应用ID> \
./scripts/verify_dify_service_catalog_sync.sh
```

完整步骤见：`docs/dify/dify-service-catalog-sync-docker-readme.md`

如果你希望按 Workspace 级别一次性同步（不逐个 app 配 key），可直接用：
```bash
DIFY_DB_JDBC_URL=jdbc:postgresql://localhost:5432/dify \
DIFY_DB_USERNAME=postgres \
DIFY_DB_PASSWORD=difyai123456 \
DIFY_DB_DRIVER_JAR_PATH=~/.m2/repository/org/postgresql/postgresql/42.7.5/postgresql-42.7.5.jar \
./scripts/verify_dify_workspace_catalog_sync.sh
```

完整步骤见：`docs/dify/dify-workspace-catalog-sync-readme.md`

---

## 12. 常见问题

1. Dify 调网关报连接失败：
- 多数是 `localhost` 地址使用错误。Dify 在容器里时请改 `host.docker.internal`。

2. 工具调用始终 401：
- 检查 Dify 导入的 OpenAPI 工具鉴权头是否带了网关 token。

3. 高风险一直被拦截：
- 检查是否传了 `confirm=true` / `confirmed=true`。
- 检查 `agent.security.policy.high-risk-action` 是否设置为 `block`。

4. Dify API 调用失败：
- 到 Dify 应用的 `Access API` 页面，复制该应用专属请求示例与 API Key。

5. OpenAPI 导入失败（schema 校验报错）：
- 优先改用兼容版：`tool-gateway-openapi.compat*.yaml`。
- 若仍失败，改用仅工具版：`tool-gateway-openapi.compat.tools-only*.yaml`（先导入 weather/db 两个工具）。
- 确认导入的是文件内容/文件上传，而不是把本地文件路径字符串粘到 URL 导入框。
- 如果报 `Missing app data in YAML content`，说明你进入了 `导入 DSL 文件`，请切回 `工具 -> OpenAPI 导入`。
- 若仍失败，建议升级到较新的 Dify 版本后重试。

---

## 13. 参考资料（官方）

1. Dify Docker Compose 部署：
- https://docs.dify.ai/getting-started/install-self-hosted/docker-compose

2. Dify 本地源码启动：
- https://docs.dify.ai/getting-started/install-self-hosted/local-source-code

3. Dify 应用 API（chat-messages / workflows）：
- https://docs.dify.ai/en/guides/application-publishing/developing-with-apis

4. Dify GitHub：
- https://github.com/langgenius/dify
